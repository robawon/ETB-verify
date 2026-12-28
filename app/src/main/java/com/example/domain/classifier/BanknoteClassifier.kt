package com.example.domain.classifier

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.domain.model.ClassificationResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * On-device Ethiopian Birr classifier backed by the DenseNet121 TFLite models from
 * yaredcomp/Ethiopian-Genuine-and-Counterfeit-Banknotes-Classification:
 * - Primary: Dense121_best_weights_mixed-III.tflite (worn & mixed banknotes)
 * - Companion: dense121.tflite (new & crisp banknotes)
 */
class BanknoteClassifier(private val context: Context) {

    private val interpreterLock = Any()
    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var mixedInterpreter: Interpreter? = null

    @Volatile
    private var newNoteInterpreter: Interpreter? = null

    @Volatile
    private var classLabels: List<String> = DEFAULT_CLASSES

    @Volatile
    private var isClosed = false

    private val modelsLoadedDeferred = CompletableDeferred<Boolean>()

    private val mixedModelFileName = "Dense121_best_weights_mixed-III.tflite"
    private val newNoteModelFileName = "dense121.tflite"
    private val labelsFileName = "labels.txt"

    companion object {
        private const val TAG = "BanknoteClassifier"
        const val INPUT_SIZE = 224
        const val MIN_CONFIDENCE_GENUINE = 0.72f
        const val MIN_CONFIDENCE_COUNTERFEIT = 0.80f
        const val MIN_MARGIN = 0.20f
        const val MIN_MARGIN_COUNTERFEIT = 0.28f
        const val HIGH_CONFIDENCE_EARLY_EXIT = 0.92f
        const val LOCAL_GENUINE_SKIP_CLOUD = 0.80f
        const val LOCAL_SUSPECT_SKIP_CLOUD = 0.92f

        /**
         * Returns true when a 0-degree landscape scan is decisive enough to skip the 180-degree check.
         */
        internal fun shouldEarlyExitOrientation(isPortrait: Boolean, angle: Float, result: ClassificationResult): Boolean {
            return !isPortrait && angle == 0f && !result.isUncertain && result.confidence >= HIGH_CONFIDENCE_EARLY_EXIT
        }

        /**
         * Evaluates class probabilities conservatively so ambiguous notes return uncertain instead of fake.
         */
        internal fun evaluateProbabilities(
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
        internal fun shouldEscalateToCloud(useCloudFallback: Boolean, localResult: ClassificationResult?): Boolean {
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
        internal fun mergeLocalAndCloud(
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
                    localResult.isGenuine != cloudResult.isGenuine -> {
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
                    val neutralConfidence = minOf(localResult.confidence, cloudResult.confidence)
                    ClassificationResult(
                        label = "uncertain",
                        isGenuine = false,
                        denomination = denom,
                        confidence = neutralConfidence,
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
         * Creates an uncertain ClassificationResult with the given reason and metadata.
         */
        internal fun buildUncertainResult(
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

        // Note: counterfeit_etb_classification.py passes OpenCV BGR frames directly to predict_image.
        // Flip this to true only if device tests against real sample notes show higher accuracy in BGR.
        private const val USE_BGR_CHANNEL_ORDER = false

        val DEFAULT_CLASSES = listOf(
            "genuine_200_etb",
            "counterfeit_200_etb",
            "genuine_100_etb",
            "counterfeit_100_etb"
        )
        val CLASSES get() = DEFAULT_CLASSES
    }

    init {
        initScope.launch {
            classLabels = loadLabelsFromAssets()
            mixedInterpreter = loadInterpreter(mixedModelFileName, "mixed/worn")
            newNoteInterpreter = loadInterpreter(newNoteModelFileName, "new-notes")
            modelsLoadedDeferred.complete(isModelLoaded())
        }
    }

    /**
     * Suspends briefly until the bundled DenseNet121 TFLite models finish loading on IO.
     */
    suspend fun awaitModelsLoaded(timeoutMs: Long = 10_000L): Boolean {
        if (isModelLoaded()) return true
        return withTimeoutOrNull(timeoutMs) { modelsLoadedDeferred.await() } ?: isModelLoaded()
    }

    /**
     * Reads class labels from assets/labels.txt if available, otherwise falls back to DEFAULT_CLASSES.
     */
    private fun loadLabelsFromAssets(): List<String> {
        return try {
            val loaded = context.assets.open(labelsFileName).bufferedReader().useLines { lines ->
                lines.map { it.trim() }.filter { it.isNotEmpty() }.toList()
            }
            if (loaded.size >= 4) loaded else DEFAULT_CLASSES
        } catch (_: Exception) {
            DEFAULT_CLASSES
        }
    }

    /**
     * Memory-maps and initializes a single TFLite interpreter from assets/ or assets/models/.
     */
    private fun loadInterpreter(fileName: String, role: String): Interpreter? {
        if (isClosed) return null
        val assetPath = findAssetPath(fileName)
        if (assetPath == null) {
            Log.i(TAG, "TFLite $role model ($fileName) not found in assets.")
            return null
        }

        return try {
            context.assets.openFd(assetPath).use { afd ->
                FileInputStream(afd.fileDescriptor).use { input ->
                    val channel = input.channel
                    val buffer = channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
                    val options = Interpreter.Options().apply {
                        setNumThreads(4)
                    }
                    val created = Interpreter(buffer, options)
                    synchronized(interpreterLock) {
                        if (isClosed) {
                            created.close()
                            null
                        } else {
                            val inShape = created.getInputTensor(0).shape().joinToString("x")
                            val outShape = created.getOutputTensor(0).shape().joinToString("x")
                            Log.i(TAG, "Loaded $role model ($assetPath) input=$inShape output=$outShape")
                            created
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not initialize TFLite $role model ($fileName)", e)
            null
        }
    }

    /**
     * Locates a model asset in either the assets root or assets/models/.
     */
    private fun findAssetPath(fileName: String): String? {
        return try {
            val rootAssets = context.assets.list("").orEmpty()
            if (fileName in rootAssets) return fileName
            val modelDirAssets = context.assets.list("models").orEmpty()
            if (fileName in modelDirAssets) return "models/$fileName"
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns whether at least one bundled TFLite model interpreter is loaded.
     */
    fun isModelLoaded(): Boolean = mixedInterpreter != null || newNoteInterpreter != null

    /**
     * Returns the names of whichever TFLite models are currently loaded in memory.
     */
    fun loadedModelNames(): List<String> = buildList {
        if (mixedInterpreter != null) add(mixedModelFileName)
        if (newNoteInterpreter != null) add(newNoteModelFileName)
    }

    /**
     * Classifies a banknote bitmap across sensible orientations using the worn/mixed DenseNet121
     * model, cross-checking with the new-banknotes DenseNet121 model when available.
     */
    fun classifyBanknote(bitmap: Bitmap, targetDenomination: Int = 0): ClassificationResult {
        val primary = mixedInterpreter ?: newNoteInterpreter
        val secondary = if (mixedInterpreter != null) newNoteInterpreter else null
        if (primary == null) {
            return uncertainResult(
                reason = "The AI model file is missing from this build, so the note cannot be checked.",
                denomination = targetDenomination
            )
        }

        return try {
            val primaryResult = evaluateAcrossOrientations(primary, bitmap, targetDenomination)
            if (secondary == null) {
                return primaryResult
            }

            // Cross-check with the companion new-notes DenseNet121 model when primary is uncertain
            // or borderline so crisp/new notes benefit from both models without slowing clear hits.
            val shouldCrossCheck = primaryResult.isUncertain || primaryResult.confidence < 0.90f
            if (!shouldCrossCheck) {
                return primaryResult
            }

            val secondaryResult = evaluateAcrossOrientations(secondary, bitmap, targetDenomination)
            mergeModelResults(primaryResult, secondaryResult, targetDenomination)
        } catch (e: Exception) {
            Log.e(TAG, "Error running TFLite inference", e)
            uncertainResult(
                reason = "Something went wrong while analysing the photo. Please try again.",
                denomination = targetDenomination
            )
        }
    }

    /**
     * Runs one TFLite interpreter across landscape or portrait orientations and guards against conflicts.
     */
    private fun evaluateAcrossOrientations(
        inter: Interpreter,
        bitmap: Bitmap,
        targetDenomination: Int
    ): ClassificationResult {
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
                if (shouldEarlyExitOrientation(isPortrait, angle, result)) {
                    break
                }
            }
        }

        val hasGenuine = definiteResults.any { it.isGenuine }
        val hasCounterfeit = definiteResults.any { !it.isGenuine }
        if (hasGenuine && hasCounterfeit) {
            val genuineResult = definiteResults.first { it.isGenuine }
            val suspectResult = definiteResults.first { !it.isGenuine }
            val denom = when {
                targetDenomination in listOf(100, 200) -> targetDenomination
                genuineResult.denomination in listOf(100, 200) -> genuineResult.denomination
                else -> suspectResult.denomination
            }
            return uncertainResult(
                reason = "Orientation check gave mixed signals. Try Cloud AI screening or inspect the note carefully by hand.",
                denomination = denom,
                confidence = minOf(genuineResult.confidence, suspectResult.confidence),
                probabilities = genuineResult.allProbabilities
            )
        }

        return bestResult ?: uncertainResult(
            reason = "Could not analyse the photo. Please try again or verify with Cloud AI.",
            denomination = targetDenomination
        )
    }

    /**
     * Combines results from the mixed/worn and new-banknotes DenseNet121 models conservatively.
     */
    private fun mergeModelResults(
        primary: ClassificationResult,
        secondary: ClassificationResult,
        targetDenomination: Int
    ): ClassificationResult {
        if (primary.isUncertain && !secondary.isUncertain) return secondary
        if (!primary.isUncertain && secondary.isUncertain) return primary
        if (primary.isUncertain && secondary.isUncertain) {
            return if (secondary.confidence > primary.confidence) secondary else primary
        }
        // Never guess Genuine if the two DenseNet121 models disagree on authenticity.
        if (primary.isGenuine != secondary.isGenuine) {
            val denom = when {
                targetDenomination in listOf(100, 200) -> targetDenomination
                primary.denomination in listOf(100, 200) -> primary.denomination
                secondary.denomination in listOf(100, 200) -> secondary.denomination
                else -> 0
            }
            return uncertainResult(
                reason = "On-device models disagreed on this photo. Place the note flat in bright even light and scan again.",
                denomination = denom,
                confidence = minOf(primary.confidence, secondary.confidence),
                probabilities = primary.allProbabilities
            )
        }
        return if (secondary.confidence > primary.confidence) secondary else primary
    }

    /**
     * Picks whichever classification result is more decisive and confident.
     */
    private fun isBetterResult(candidate: ClassificationResult, current: ClassificationResult): Boolean {
        if (!candidate.isUncertain && current.isUncertain) return true
        if (candidate.isUncertain && !current.isUncertain) return false
        return candidate.confidence > current.confidence
    }

    /**
     * Resizes and normalizes one oriented bitmap to match the interpreter's tensor shape and runs inference.
     */
    private fun runSingleInference(
        inter: Interpreter,
        bitmap: Bitmap,
        targetDenomination: Int
    ): ClassificationResult {
        val inputShape = inter.getInputTensor(0).shape()
        val inputH = if (inputShape.size >= 3 && inputShape[1] > 0) inputShape[1] else INPUT_SIZE
        val inputW = if (inputShape.size >= 3 && inputShape[2] > 0) inputShape[2] else INPUT_SIZE
        val outputShape = inter.getOutputTensor(0).shape()
        val outputCount = if (outputShape.size >= 2 && outputShape[1] > 0) outputShape[1] else classLabels.size

        val scaled = Bitmap.createScaledBitmap(bitmap, inputW, inputH, true)
        val byteBuffer = ByteBuffer.allocateDirect(1 * inputH * inputW * 3 * 4)
        byteBuffer.order(ByteOrder.nativeOrder())
        byteBuffer.rewind()

        val intValues = IntArray(inputH * inputW)
        scaled.getPixels(intValues, 0, inputW, 0, 0, inputW, inputH)

        var pixelIdx = 0
        for (i in 0 until inputH) {
            for (j in 0 until inputW) {
                val pixel = intValues[pixelIdx++]
                val r = ((pixel shr 16) and 0xFF) / 255.0f
                val g = ((pixel shr 8) and 0xFF) / 255.0f
                val b = (pixel and 0xFF) / 255.0f
                if (USE_BGR_CHANNEL_ORDER) {
                    byteBuffer.putFloat(b)
                    byteBuffer.putFloat(g)
                    byteBuffer.putFloat(r)
                } else {
                    byteBuffer.putFloat(r)
                    byteBuffer.putFloat(g)
                    byteBuffer.putFloat(b)
                }
            }
        }

        val outputProbArray = Array(1) { FloatArray(outputCount) }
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

        val labels = if (classLabels.size == probabilities.size) classLabels else DEFAULT_CLASSES
        val evaluated = evaluateProbabilities(probabilities, labels, targetDenomination)
        Log.i(
            TAG,
            "target=$targetDenomination predicted=${evaluated.rawLabel} (${(evaluated.confidence * 100).toInt()}%, uncertain=${evaluated.isUncertain}) probs=${evaluated.allProbabilities}"
        )
        return evaluated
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
    ): ClassificationResult = buildUncertainResult(
        reason = reason,
        denomination = denomination,
        confidence = confidence,
        probabilities = probabilities
    )

    /**
     * Closes both TFLite interpreters and releases native resources.
     */
    fun close() {
        synchronized(interpreterLock) {
            isClosed = true
            modelsLoadedDeferred.complete(false)
            initScope.cancel()
            mixedInterpreter?.close()
            mixedInterpreter = null
            newNoteInterpreter?.close()
            newNoteInterpreter = null
        }
    }
}
