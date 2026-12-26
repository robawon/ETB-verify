package com.example.domain.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.regex.Pattern
import kotlin.coroutines.resume

class BanknoteSerialOcr {
    private var recognizer: TextRecognizer? = null
    private val serialPattern = Pattern.compile("(?i)\\b([A-Z]{1,2})\\s?(\\d{7})\\b")

    private fun getOrCreateRecognizer(): TextRecognizer {
        return recognizer ?: TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).also {
            recognizer = it
        }
    }

    /**
     * Extracts and formats the serial number from the bitmap using OCR, returning empty string on failure or absence.
     */
    suspend fun extractSerialNumber(bitmap: Bitmap): String {
        val enhanced = com.example.domain.classifier.ImagePreprocessor.enhanceLowQualityBitmap(
            source = bitmap,
            stretchLowContrast = true
        )
        try {
            val rotations = listOf(0, 90, 270, 180)
            for (rotation in rotations) {
                val found = extractAtRotation(enhanced, rotation)
                if (found.isNotBlank()) return found
            }
            return ""
        } finally {
            if (enhanced !== bitmap && !enhanced.isRecycled) {
                enhanced.recycle()
            }
        }
    }

    private suspend fun extractAtRotation(bitmap: Bitmap, rotationDegrees: Int): String =
        suspendCancellableCoroutine { cont ->
            try {
                val image = InputImage.fromBitmap(bitmap, rotationDegrees)
                getOrCreateRecognizer().process(image)
                    .addOnSuccessListener { visionText ->
                        if (!cont.isActive) return@addOnSuccessListener
                        val fullText = visionText.text
                        val matcher = serialPattern.matcher(fullText)
                        if (matcher.find()) {
                            val prefix = matcher.group(1)?.uppercase() ?: ""
                            val digits = matcher.group(2) ?: ""
                            if (prefix.isNotBlank() && digits.isNotBlank()) {
                                cont.resume("$prefix $digits")
                            } else {
                                cont.resume("")
                            }
                        } else {
                            cont.resume("")
                        }
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume("")
                    }
            } catch (_: Exception) {
                if (cont.isActive) cont.resume("")
            }
        }

    fun close() {
        recognizer?.close()
        recognizer = null
    }
}
