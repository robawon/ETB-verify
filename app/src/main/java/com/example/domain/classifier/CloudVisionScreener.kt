package com.example.domain.classifier

import android.graphics.Bitmap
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

private const val TAG = "CloudVisionScreener"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_DIMENSION_PX = 1024
private const val MIN_SCREENING_CONFIDENCE = 0.55f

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
    "deadline exceeded"
)

/**
 * Cloud-based preliminary visual screening helper using Firebase AI Logic (Gemini).
 * Acts ONLY as a fallback when the on-device TFLite model is unavailable and the user
 * has explicitly opted in. Never represents itself as an official bank verification.
 */
class CloudVisionScreener {

    private val screeningSchema = Schema.obj(
        properties = mapOf(
            "verdict" to Schema.enumeration(
                values = listOf("likely_genuine", "suspect", "uncertain"),
                description = "Preliminary visual screening outcome only. Use uncertain if lighting, blur, crop, or visual evidence is insufficient."
            ),
            "denomination" to Schema.integer(
                description = "Detected Ethiopian Birr denomination: 200, 100, or 0 if not clearly visible."
            ),
            "confidence" to Schema.double(
                description = "Conservative visual confidence between 0.0 and 1.0."
            ),
            "summary" to Schema.string(
                description = "One plain-language sentence explaining the visual observation as a preliminary screening aid."
            ),
            "visibleChecks" to Schema.array(
                items = Schema.string(),
                description = "Short bullet notes of visible visual cues (e.g., denomination numeral, portrait area, print contrast, security thread hint)."
            ),
            "concerns" to Schema.array(
                items = Schema.string(),
                description = "Short bullet notes of visible anomalies, wear, blur, or missing visual cues."
            ),
            "lightingIssue" to Schema.boolean(
                description = "True if the photo is too dark, blurry, glared, tilted, or partially cropped to screen reliably."
            )
        )
    )

    private fun screeningConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = screeningSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPrompt = content {
        text(
            "You are a conservative visual screening helper for Ethiopian Birr (ETB) banknotes, specifically the 2020/2023 National Bank of Ethiopia 100 ETB and 200 ETB series. " +
                "Known visual layout references: " +
                "(1) 100 ETB (blue palette): Fasil Ghebbi castle and Aksum obelisk motif, roaring lion watermark area, segmented red/orange/gold metallic windowed security thread, 'ONE HUNDRED BIRR' / 'መቶ ብር', sharp guilloche borders, and crisp serial numbers on opposite edges. " +
                "(2) 200 ETB (purple/magenta palette): dove carrying an olive branch, green-to-gold shifting outline map of Ethiopia, segmented green metallic windowed security thread, 'TWO HUNDRED BIRR' / 'ሁለት መቶ ብር', sharp guilloche borders, and crisp serial numbers. " +
                "Check carefully for visual counterfeit red flags: mirrored or reversed text/numbers (backwards lettering), flat/printed-on or missing metallic windowed security thread, washed-out/incorrect paper tint or color shifts (especially a bluish/cyan/grey wash on a 200 ETB note instead of crisp off-white and purple-magenta ink), dull or flat-looking green Ethiopia map patch, photocopy halftone dots or uneven ink bleed, softened/fuzzy fine guilloche lines or smudged dove/castle micro-details, distorted/altered serial typography, misaligned borders, or heavy digital/screen moiré artifacts. " +
                "Ordinary smartphone photos taken in decent light cannot verify raised intaglio ink, UV fluorescence, or magnetic ink, so always note this as a preliminary visual screening aid — never claim official bank proof. " +
                "If ANY clear counterfeit red flag appears (including a blue/washed-out tint, dull ink, blurry fine lines, mirrored text, or flat security thread — even if the dove/castle layout and serial numbers look right), return verdict='suspect'. " +
                "Return verdict='likely_genuine' ONLY when the paper tone, purple/blue palette, metallic thread, fine guilloche sharpness, artwork, and numerals all look crisp and consistent with a genuine note with no counterfeit anomalies. " +
                "For lower-resolution, compressed, dim, or rotated photos, still give your best conservative preliminary verdict whenever key features remain recognizable — simply lower confidence and mention image quality in concerns. " +
                "Only return verdict='uncertain' with lightingIssue=true if the image is not an ETB banknote or is genuinely unreadable."
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = screeningConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = screeningConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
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

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    /**
     * Resizes bitmap down so upload payloads stay fast and well under 20MB.
     */
    private fun resizeForScreening(source: Bitmap): Bitmap {
        val maxSide = maxOf(source.width, source.height)
        if (maxSide <= MAX_IMAGE_DIMENSION_PX) return source
        val scale = MAX_IMAGE_DIMENSION_PX.toFloat() / maxSide.toFloat()
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    suspend fun screenBanknote(
        bitmap: Bitmap,
        targetDenomination: Int = 0
    ): ClassificationResult {
        val enhancedBitmap = ImagePreprocessor.enhanceLowQualityBitmap(bitmap, stretchLowContrast = false)
        val scaledBitmap = resizeForScreening(enhancedBitmap)
        val denomHint = if (targetDenomination in listOf(100, 200)) {
            "The user selected $targetDenomination ETB as the expected denomination."
        } else {
            "Auto-detect whether this is a 100 ETB or 200 ETB note from the image."
        }

        val prompt = content {
            image(scaledBitmap)
            text(
                "Perform a preliminary visual screening of this Ethiopian Birr banknote photo (note may be low-resolution, compressed, dim, creased, rotated, or mirrored — inspect text orientation carefully!). $denomHint " +
                    "Check: (1) denomination numerals & color palette (100 ETB blue vs 200 ETB purple/magenta), (2) text/serial orientation (flag mirrored/reversed text immediately as suspect), " +
                    "(3) windowed metallic security thread (missing, flat printed-on, or misaligned), (4) print sharpness & paper texture (photocopy blur, ink bleed, washed-out hues, blotches), " +
                    "(5) artwork details (castle/obelisk/lion on 100 ETB; dove/Ethiopia map on 200 ETB). " +
                    "Note any photo quality limits in concerns, and list concrete visual observations in visibleChecks."
            )
        }

        return try {
            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return uncertainScreening(
                    reason = "Cloud AI returned an empty response. Please try again or check the note by hand.",
                    denomination = targetDenomination
                )
            }

            parseScreeningJson(jsonString, targetDenomination)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Cloud AI screening timed out after fallback", e)
            uncertainScreening(
                reason = "Cloud AI screening timed out. Check your internet connection or verify the note by hand.",
                denomination = targetDenomination
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cloud AI screening failed", e)
            val rawMessage = e.localizedMessage.orEmpty()
            val reason = if ("app check" in rawMessage.lowercase()) {
                "Cloud AI screening rejected by Firebase App Check on this build. For a local debug phone install, register this device's debug token from Logcat in Firebase Console (or use a release build). Check the note by hand."
            } else {
                "Cloud AI screening unavailable (${rawMessage.ifBlank { "network or access error" }}). Check the note by hand."
            }
            uncertainScreening(
                reason = reason,
                denomination = targetDenomination
            )
        } finally {
            if (scaledBitmap !== enhancedBitmap && scaledBitmap !== bitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
            if (enhancedBitmap !== bitmap && !enhancedBitmap.isRecycled) {
                enhancedBitmap.recycle()
            }
        }
    }

    private fun parseScreeningJson(
        jsonString: String,
        targetDenomination: Int
    ): ClassificationResult {
        val json = JSONObject(jsonString)
        val verdict = json.optString("verdict", "uncertain").lowercase().trim()
        val rawDenom = json.optInt("denomination", 0)
        val denom = when {
            rawDenom in listOf(100, 200) -> rawDenom
            targetDenomination in listOf(100, 200) -> targetDenomination
            else -> 0
        }
        val confidence = json.optDouble("confidence", 0.0).toFloat().coerceIn(0f, 1f)
        val summary = json.optString("summary", "").trim()
        val lightingIssue = json.optBoolean("lightingIssue", false)

        val visibleChecks = mutableListOf<String>()
        json.optJSONArray("visibleChecks")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let(visibleChecks::add)
            }
        }

        val concerns = mutableListOf<String>()
        json.optJSONArray("concerns")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let(concerns::add)
            }
        }

        if (lightingIssue || verdict == "uncertain" || confidence < MIN_SCREENING_CONFIDENCE || denom !in listOf(100, 200)) {
            val uncertainMsg = summary.ifBlank {
                "Photo quality or visual evidence wasn't clear enough for preliminary screening. Place the note flat in good light and try again."
            }
            return ClassificationResult(
                label = "uncertain",
                isGenuine = false,
                denomination = denom,
                confidence = confidence,
                serialNumber = "",
                defects = concerns,
                rawLabel = "cloud_uncertain",
                isUncertain = true,
                uncertainReason = uncertainMsg,
                analysisSource = SOURCE_CLOUD_AI,
                screeningSummary = uncertainMsg,
                visibleChecks = visibleChecks
            )
        }

        val isLikelyGenuine = verdict == "likely_genuine"
        val denomSuffix = denom.toString()
        val mappedLabel = if (isLikelyGenuine) "genuine_${denomSuffix}_etb" else "counterfeit_${denomSuffix}_etb"

        return ClassificationResult(
            label = mappedLabel,
            isGenuine = isLikelyGenuine,
            denomination = denom,
            confidence = confidence,
            serialNumber = "",
            defects = concerns,
            rawLabel = mappedLabel,
            isUncertain = false,
            uncertainReason = "",
            analysisSource = SOURCE_CLOUD_AI,
            screeningSummary = summary,
            visibleChecks = visibleChecks
        )
    }

    private fun uncertainScreening(reason: String, denomination: Int): ClassificationResult {
        return ClassificationResult(
            label = "uncertain",
            isGenuine = false,
            denomination = if (denomination in listOf(100, 200)) denomination else 0,
            confidence = 0f,
            serialNumber = "",
            defects = emptyList(),
            rawLabel = "cloud_uncertain",
            isUncertain = true,
            uncertainReason = reason,
            analysisSource = SOURCE_CLOUD_AI,
            screeningSummary = reason,
            visibleChecks = emptyList()
        )
    }

    companion object {
        const val SOURCE_CLOUD_AI = "cloud_ai_screening"
    }
}
