package com.example.domain.classifier

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Decodes gallery/resource images with EXIF orientation correction and safe downsampling,
 * enhances low-quality/dim photos for inference, and crops live camera captures to the viewfinder.
 */
object ImagePreprocessor {

    private const val MAX_DECODE_DIMENSION_PX = 1600
    private const val MIN_ANALYSIS_DIMENSION_PX = 448
    private const val VIEWFINDER_ASPECT_RATIO = 1.75f
    private const val MAX_FALLBACK_BYTES = 16 * 1024 * 1024

    /**
     * Decodes a gallery [Uri] into an upright, memory-safe [Bitmap], applying EXIF rotation/flip.
     * Accepts images of any resolution, including small/low-quality thumbnails and compressed JPEGs/WebPs.
     */
    fun decodeGalleryBitmap(context: Context, uri: Uri): Bitmap? {
        // Primary path on API 28+: ImageDecoder handles EXIF, WebP, HEIC, and single-pass streams natively.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val maxSide = maxOf(info.size.width, info.size.height)
                    if (maxSide > MAX_DECODE_DIMENSION_PX) {
                        val scale = MAX_DECODE_DIMENSION_PX.toFloat() / maxSide.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * scale).roundToInt().coerceAtLeast(1),
                            (info.size.height * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
                return decoded.copy(Bitmap.Config.ARGB_8888, false) ?: decoded
            } catch (_: Exception) {
                // Fall back to BitmapFactory path below
            }
        }

        // Standard BitmapFactory path with bounds probing
        val streamDecoded = try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW > 0 && srcH > 0) {
                var sampleSize = 1
                while (maxOf(srcW, srcH) / sampleSize > MAX_DECODE_DIMENSION_PX) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }

        // Fallback for providers that disallow reopening the input stream or report unknown bounds
        val rawBitmap = streamDecoded ?: try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.isEmpty() || bytes.size > MAX_FALLBACK_BYTES) return@use null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sampleSize = 1
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                if (maxSide > 0) {
                    while (maxSide / sampleSize > MAX_DECODE_DIMENSION_PX) {
                        sampleSize *= 2
                    }
                }
                BitmapFactory.decodeByteArray(
                    bytes,
                    0,
                    bytes.size,
                    BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                )
            }
        } catch (_: Exception) {
            null
        } ?: return null

        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        return applyExifOrientation(rawBitmap, orientation)
    }

    /**
     * Decodes a bundled drawable resource without density inflation or main-thread OOM risk.
     */
    fun decodeResourceBitmap(context: Context, resId: Int): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
                inScaled = false
            }
            BitmapFactory.decodeResource(context.resources, resId, boundsOpts)
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sampleSize = 1
            while (maxOf(srcW, srcH) / sampleSize > MAX_DECODE_DIMENSION_PX) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeResource(context.resources, resId, decodeOpts)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Loads a saved local photo file path into a memory-safe [Bitmap] for Cloud AI re-verification.
     */
    fun decodeFileBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, boundsOpts)
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sampleSize = 1
            while (maxOf(srcW, srcH) / sampleSize > MAX_DECODE_DIMENSION_PX) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(path, decodeOpts) ?: return null
            val orientation = try {
                ExifInterface(path).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } catch (_: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }
            applyExifOrientation(decoded, orientation)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Gently improves very small or poorly exposed images before running AI/OCR analysis.
     * Leaves contrast untouched by default so faded/washed-out counterfeit print cues stay visible;
     * set [stretchLowContrast] to true only for text/serial OCR.
     */
    fun enhanceLowQualityBitmap(source: Bitmap, stretchLowContrast: Boolean = false): Bitmap {
        var working = source
        val maxSide = maxOf(working.width, working.height)
        if (maxSide in 1 until MIN_ANALYSIS_DIMENSION_PX) {
            val scale = MIN_ANALYSIS_DIMENSION_PX.toFloat() / maxSide.toFloat()
            val targetW = (working.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (working.height * scale).roundToInt().coerceAtLeast(1)
            working = try {
                Bitmap.createScaledBitmap(working, targetW, targetH, true)
            } catch (_: Exception) {
                working
            }
        }

        // Sample a tiny 48x48 thumbnail to estimate luminance and contrast spread quickly.
        val sample = try {
            Bitmap.createScaledBitmap(working, 48, 48, true)
        } catch (_: Exception) {
            return working
        }
        val pixels = IntArray(48 * 48)
        sample.getPixels(pixels, 0, 48, 0, 0, 48, 48)
        if (sample !== working && !sample.isRecycled) {
            sample.recycle()
        }

        var sumLuma = 0.0
        var sumSqLuma = 0.0
        for (px in pixels) {
            val luma = 0.299 * Color.red(px) + 0.587 * Color.green(px) + 0.114 * Color.blue(px)
            sumLuma += luma
            sumSqLuma += luma * luma
        }
        val count = pixels.size.coerceAtLeast(1)
        val mean = sumLuma / count
        val variance = (sumSqLuma / count) - (mean * mean)
        val stdDev = kotlin.math.sqrt(variance.coerceAtLeast(0.0))

        // Only adjust exposure when genuinely dark/blown-out; only boost contrast when asked (OCR).
        val isDim = mean < 72.0
        val isOverexposed = mean > 225.0
        val shouldBoostContrast = stretchLowContrast && stdDev < 42.0
        if (!isDim && !isOverexposed && !shouldBoostContrast) {
            return working
        }

        val contrast = when {
            shouldBoostContrast -> (54.0 / stdDev.coerceAtLeast(18.0)).toFloat().coerceIn(1.1f, 1.5f)
            else -> 1.0f
        }
        val brightness = when {
            isDim -> ((112.0 - mean) * 0.7).toFloat().coerceIn(12f, 48f)
            isOverexposed -> ((198.0 - mean) * 0.6).toFloat().coerceIn(-30f, -8f)
            else -> 0f
        }

        return try {
            val adjusted = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(adjusted)
            val offset = brightness + 128f * (1f - contrast)
            val matrix = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, offset,
                    0f, contrast, 0f, 0f, offset,
                    0f, 0f, contrast, 0f, offset,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(matrix)
            }
            canvas.drawBitmap(working, 0f, 0f, paint)
            if (working !== source && !working.isRecycled) {
                working.recycle()
            }
            adjusted
        } catch (_: Exception) {
            working
        }
    }

    /**
     * Rotates a [Bitmap] by the given clockwise [degrees] angle.
     */
    fun rotateBitmap(source: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return source
        return try {
            val matrix = Matrix().apply { postRotate(degrees) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } catch (_: Exception) {
            source
        }
    }

    /**
     * Crops a full camera sensor frame to a centered banknote region matching the viewfinder ratio
     * (with generous padding so note borders aren't clipped).
     */
    fun cropToBanknoteViewfinder(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return source

        val isPortrait = h > w
        val targetRatio = if (isPortrait) VIEWFINDER_ASPECT_RATIO else maxOf(1.5f, w.toFloat() / h.toFloat())

        val cropW: Int
        val cropH: Int
        if (isPortrait) {
            cropW = (w * 0.96f).roundToInt().coerceAtLeast(1)
            cropH = (cropW / targetRatio * 1.15f).roundToInt().coerceIn(1, h)
        } else {
            cropW = (w * 0.94f).roundToInt().coerceAtLeast(1)
            cropH = min(h, (h * 0.94f).roundToInt()).coerceAtLeast(1)
        }

        val left = ((w - cropW) / 2).coerceIn(0, (w - 1).coerceAtLeast(0))
        val top = ((h - cropH) / 2).coerceIn(0, (h - 1).coerceAtLeast(0))
        val safeW = cropW.coerceAtMost(w - left)
        val safeH = cropH.coerceAtMost(h - top)

        return if (safeW > 0 && safeH > 0 && (safeW != w || safeH != h)) {
            Bitmap.createBitmap(source, left, top, safeW, safeH)
        } else {
            source
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (transformed !== bitmap && !bitmap.isRecycled) {
                bitmap.recycle()
            }
            transformed
        } catch (_: Exception) {
            bitmap
        }
    }
}
