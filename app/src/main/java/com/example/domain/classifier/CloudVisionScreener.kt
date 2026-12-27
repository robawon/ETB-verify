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
private const val MIN_GENUINE_CONFIDENCE = 0.65f
private const val MIN_SUSPECT_CONFIDENCE = 0.80f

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
            "You are a fair, balanced visual screening helper for Ethiopian Birr (ETB) banknotes, specifically the 2020/2023 National Bank of Ethiopia 100 ETB and 200 ETB series. " +
                "Known visual layout references: " +
                "(1) 100 ETB (blue palette): Fasil Ghebbi castle and Aksum obelisk motif, roaring lion watermark area, segmented red/orange/gold metallic windowed security thread, 'ONE HUNDRED BIRR' / 'መቶ ብር', guilloche borders, and serial numbers on opposite edges. " +
                "(2) 200 ETB (purple/magenta palette): dove carrying an olive branch, green-to-gold shifting outline map of Ethiopia, segmented green metallic windowed security thread, 'TWO HUNDRED BIRR' / 'ሁለት መቶ ብር', guilloche borders, and serial numbers. " +
                "IMPORTANT — REAL SMARTPHONE PHOTO ARTIFACTS ARE NOT COUNTERFEIT PROOF: " +
                "Indoor warm/cool lighting and white balance frequently shift a purple 200 ETB note toward bluish/pink/grey or make a blue 100 ETB note look darker/warmer. " +
                "A metallic security thread or shifting Ethiopia map photographed straight-on from a single angle often looks dark, flat, or matte rather than shiny. " +
                "Ordinary circulated banknotes naturally show folds, creases, stains, and softened ink. " +
                "Phone cameras also introduce mild softness, shadows, glare, and JPEG compression. " +
                "NEVER return verdict='suspect' solely because of color cast, lighting tint, single-angle dull metallic sheen, circulation wear, creases, glare, mild blur, or photo compression. " +
                "Return verdict='suspect' ONLY when you see clear, unmistakable counterfeit defects that normal photography cannot explain — such as mirrored/reversed text or numerals, blatantly wrong denomination artwork/layout, obvious photocopy halftone dots or severe ink bleed, completely missing/unsegmented printed-on security thread structure, fabricated or distorted serial typography, or clearly mismatched/misprinted borders. " +
                "Return verdict='likely_genuine' when the denomination artwork, layout, text orientation, numerals, color family, and security thread placement are consistent with a genuine note and there are no unmistakable counterfeit defects (note lighting/wear caveats in concerns as informational notes if present). " +
                "Return verdict='uncertain' with lightingIssue=true whenever the image is too dim, blurry, glared, cropped, color-cast, or ambiguous to judge confidently — prefer uncertain over falsely flagging a real note as suspect. " +
                "Always frame the summary as a preliminary visual screening aid — never claim official bank proof."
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
                "Perform a fair preliminary visual screening of this Ethiopian Birr banknote photo (keep in mind phone lighting, white balance, single-angle metallic sheen, creases, wear, and mild blur are normal on real bills). $denomHint " +
                    "Check: (1) denomination numerals & overall color family (100 ETB blue vs 200 ETB purple/magenta), (2) text/serial orientation (flag clearly mirrored/reversed lettering as suspect), " +
                    "(3) windowed metallic security thread placement (remember it can look dark/flat from one angle — only flag if clearly missing or obviously fake-printed), " +
                    "(4) clear counterfeit print defects (obvious halftone photocopy dots, severe ink bleed, fabricated fonts, or wrong layout — do not treat mild camera softness as fake), " +
                    "(5) artwork match (castle/obelisk/lion on 100 ETB; dove/Ethiopia map on 200 ETB). " +
                    "If photo quality or lighting makes authenticity unclear, return verdict='uncertain' with lightingIssue=true rather than calling a real note suspect."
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

        /**
         * Parses structured Cloud AI JSON and applies conservative confidence thresholds for genuine vs suspect verdicts.
         */
        internal fun parseScreeningJson(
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

            val requiredConfidence = when (verdict) {
                "likely_genuine" -> MIN_GENUINE_CONFIDENCE
                "suspect" -> MIN_SUSPECT_CONFIDENCE
                else -> 1f
            }

            if (lightingIssue ||
                verdict !in listOf("likely_genuine", "suspect") ||
                confidence < requiredConfidence ||
                denom !in listOf(100, 200)
            ) {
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
    }
}
