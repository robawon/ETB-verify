package com.example.data.firebase

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.example.domain.model.ClassificationResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "BanknoteVisionService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_DIM_PX = 1024

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class BanknoteVisionAssessment(
    val isBanknote: Boolean,
    val denomination: Int,
    val serialNumber: String,
    val visualRiskLevel: String,
    val confidence: Float,
    val visibleIssues: List<String>,
    val manualCheckTipsEn: List<String>,
    val manualCheckTipsAm: List<String>,
    val summaryEn: String,
    val summaryAm: String
)

data class VisionInspectionOutput(
    val assessment: BanknoteVisionAssessment,
    val modelUsed: String,
    val latencyMs: Long
)

/**
 * Pure JSON parser for structured Gemini vision output, kept separate for JVM unit testing.
 */
object BanknoteVisionParser {
    private val VALID_RISK_LEVELS = setOf("LOW", "MEDIUM", "HIGH", "UNCERTAIN")
    private val VALID_DENOMS = setOf(0, 10, 50, 100, 200)

    fun parseJson(rawJson: String): BanknoteVisionAssessment {
        val json = JSONObject(rawJson)
        val isBanknote = json.optBoolean("isBanknote", false)
        val rawDenom = json.optInt("denomination", 0)
        val denomination = if (rawDenom in VALID_DENOMS) rawDenom else 0
        val serial = json.optString("serialNumber", "").trim()
        val rawRisk = json.optString("visualRiskLevel", "UNCERTAIN").trim().uppercase()
        val visualRiskLevel = if (rawRisk in VALID_RISK_LEVELS) rawRisk else "UNCERTAIN"
        val confidence = json.optDouble("confidence", 0.0).toFloat().coerceIn(0f, 1f)

        val visibleIssues = readStringArray(json, "visibleIssues")
        val manualTipsEn = readStringArray(json, "manualCheckTipsEn")
        val manualTipsAm = readStringArray(json, "manualCheckTipsAm")
        val summaryEn = json.optString("summaryEn", "").trim()
        val summaryAm = json.optString("summaryAm", "").trim()

        return BanknoteVisionAssessment(
            isBanknote = isBanknote,
            denomination = denomination,
            serialNumber = serial,
            visualRiskLevel = visualRiskLevel,
            confidence = confidence,
            visibleIssues = visibleIssues,
            manualCheckTipsEn = manualTipsEn,
            manualCheckTipsAm = manualTipsAm,
            summaryEn = summaryEn,
            summaryAm = summaryAm
        )
    }

    private fun readStringArray(json: JSONObject, key: String): List<String> {
        val arr = json.optJSONArray(key) ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i, "").trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }

    /**
     * Maps a structured visual assessment into a ClassificationResult while framing
     * the result honestly as an Assisted Visual Check (not bank-certified proof).
     */
    fun toClassificationResult(
        output: VisionInspectionOutput,
        fallbackDenomination: Int,
        ocrSerialFallback: String,
        captureQualityNote: String
    ): ClassificationResult {
        val a = output.assessment
        val denom = when {
            a.denomination in listOf(10, 50, 100, 200) -> a.denomination
            fallbackDenomination in listOf(10, 50, 100, 200) -> fallbackDenomination
            else -> 200
        }
        val finalSerial = a.serialNumber.ifBlank { ocrSerialFallback.trim() }

        val isUncertain = !a.isBanknote || a.visualRiskLevel == "UNCERTAIN"
        val isGenuineVisual = !isUncertain && a.visualRiskLevel == "LOW"
        val riskLabel = when {
            isUncertain -> "uncertain"
            isGenuineVisual -> "genuine_${denom}_etb"
            else -> "counterfeit_${denom}_etb"
        }

        val uncertainReason = when {
            !a.isBanknote -> "No Ethiopian Birr note was clearly detected in the photo. Place the note flat in good light and try again."
            isUncertain -> a.summaryEn.ifBlank { "Image is too unclear for visual inspection. Retake flat with even lighting." }
            else -> ""
        }

        return ClassificationResult(
            label = riskLabel,
            isGenuine = isGenuineVisual,
            denomination = denom,
            confidence = a.confidence,
            serialNumber = finalSerial,
            defects = a.visibleIssues,
            rawLabel = riskLabel,
            allProbabilities = emptyMap(),
            isUncertain = isUncertain,
            uncertainReason = uncertainReason,
            inferenceTimeMs = output.latencyMs,
            modelStatusLabel = "Cloud Vision AI (${output.modelUsed})",
            inputSpec = "JPEG ≤1024px • Assisted Visual Check",
            captureQualityNote = captureQualityNote,
            inspectionSource = "CLOUD_VISION",
            aiRiskLevel = a.visualRiskLevel,
            aiSummaryEn = a.summaryEn,
            aiSummaryAm = a.summaryAm,
            aiManualTipsEn = a.manualCheckTipsEn,
            aiManualTipsAm = a.manualCheckTipsAm
        )
    }
}

/**
 * Multimodal Cloud Vision AI analyzer powered by Firebase AI Logic (Gemini).
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW) with automatic failover to
 * gemini-3.5-flash-lite (ThinkingLevel.MINIMAL) on transient errors/timeouts.
 */
class BanknoteVisionService {

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "isBanknote" to Schema.boolean(description = "True if the photo clearly shows a physical banknote."),
            "denomination" to Schema.integer(description = "Ethiopian Birr denomination if visible: 200, 100, 50, 10, or 0 if unknown."),
            "serialNumber" to Schema.string(description = "Exact printed serial number if readable, otherwise empty string."),
            "visualRiskLevel" to Schema.enumeration(
                values = listOf("LOW", "MEDIUM", "HIGH", "UNCERTAIN"),
                description = "Visual inspection risk level ONLY from image appearance: LOW (no obvious visual red flags), MEDIUM (minor print/lighting anomaly or unclear details), HIGH (strong visible signs of photocopy, screen recapture, cut/pasted patch, or poor print quality), UNCERTAIN (not a clear banknote photo)."
            ),
            "confidence" to Schema.double(description = "Estimated confidence in this visual assessment between 0.0 and 1.0."),
            "visibleIssues" to Schema.array(
                items = Schema.string(),
                description = "Short, concrete visual observations or anomalies seen in the photo."
            ),
            "manualCheckTipsEn" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 concise physical checks the user should perform by hand in English (tilt, watermark, raised ink, security thread)."
            ),
            "manualCheckTipsAm" to Schema.array(
                items = Schema.string(),
                description = "The same 2 to 4 concise physical checks written naturally in Amharic."
            ),
            "summaryEn" to Schema.string(description = "One or two honest, plain-language English sentences noting this is an assisted visual check, not a bank-certified guarantee."),
            "summaryAm" to Schema.string(description = "One or two honest, plain-language Amharic sentences noting this is an assisted visual check, not a bank-certified guarantee.")
        )
    )

    private val systemPrompt = """
        You are an Ethiopian Birr banknote visual inspection assistant inside the ETB verify mobile app.
        Inspect the provided photograph carefully and return strictly structured JSON matching the schema.

        Critical honesty rules:
        - A single smartphone photo CANNOT definitively prove a banknote is genuine or counterfeit because security threads, watermarks, UV ink, and raised intaglio printing require physical inspection.
        - Therefore, NEVER claim bank-certified certainty. Frame your summary as an assisted visual check.
        - Look for visible cues: correct Ethiopian Birr denomination (10, 50, 100, 200), clear printed serial number, blurry/dot-matrix photocopy patterns, moire lines from a screen, misaligned borders, washed-out colors, torn/taped/altered sections, or missing/faked shiny stripe appearance.
        - If the photo is NOT a banknote, is heavily cropped, blurry, dark, or overexposed, set visualRiskLevel to UNCERTAIN and explain clearly.
        - Keep visualRiskLevel LOW only when the photo looks like a clear, normal printed banknote with no obvious visual anomalies.
        - Use MEDIUM when something looks slightly off or partially obscured.
        - Use HIGH only for strong visible anomalies (photocopy/print banding, screen recapture moire, obvious tampering, wrong layout/numbers).
        - Provide 2 to 4 practical physical verification tips in both English and Amharic.
    """.trimIndent()

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = this@BanknoteVisionService.responseSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        // gemini-4-hydrogen requires ThinkingLevel.LOW (MINIMAL throws HTTP 400).
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun downscaleForUpload(source: Bitmap): Bitmap {
        val largest = max(source.width, source.height)
        if (largest <= MAX_IMAGE_DIM_PX) return source
        val scale = MAX_IMAGE_DIM_PX.toFloat() / largest.toFloat()
        val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    /**
     * Runs multimodal Gemini inspection with split-timeout failover.
     * Transparently returns Result.failure on network/App Check/timeout errors without mock fallbacks.
     */
    suspend fun inspectBanknote(
        bitmap: Bitmap,
        hintDenomination: Int
    ): Result<VisionInspectionOutput> {
        val startMs = SystemClock.elapsedRealtime()
        val prepared = downscaleForUpload(bitmap)
        val denomHint = if (hintDenomination in listOf(10, 50, 100, 200)) {
            "The user selected denomination hint: $hintDenomination ETB (verify visually from the photo)."
        } else {
            "No denomination hint selected; identify from the photo if visible."
        }

        val prompt = content {
            text(systemPrompt)
            image(prepared)
            text("$denomHint Inspect this image and return the JSON assessment.")
        }

        return try {
            val (rawJson, modelName) = runWithFallback { model, name ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString() to name
            }

            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Cloud Vision AI returned an empty response."))
            }

            val assessment = BanknoteVisionParser.parseJson(rawJson)
            val latencyMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(0L)
            Result.success(
                VisionInspectionOutput(
                    assessment = assessment,
                    modelUsed = modelName,
                    latencyMs = latencyMs
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Cloud Vision AI timed out after fallback attempt", e)
            Result.failure(
                Exception("Cloud Vision AI timed out. Check your internet connection and try again.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cloud Vision AI inspection failed", e)
            val message = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Cloud Vision AI inspection failed."
            Result.failure(Exception(message, e))
        } finally {
            if (prepared !== bitmap && !prepared.isRecycled) {
                prepared.recycle()
            }
        }
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel, PRIMARY_MODEL) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel, FALLBACK_MODEL) }
    }
}
