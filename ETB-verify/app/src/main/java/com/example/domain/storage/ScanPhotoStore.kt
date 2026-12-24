package com.example.domain.storage

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Saves a compressed JPEG copy of a captured banknote bitmap to app-private storage.
 * Returns the absolute file path, or an empty string if saving fails.
 */
fun saveScanPhoto(context: Context, bitmap: Bitmap): String {
    return try {
        val photosDir = File(context.filesDir, "scan_photos")
        if (!photosDir.exists()) {
            photosDir.mkdirs()
        }

        val width = bitmap.width
        val height = bitmap.height
        val maxSide = 1024
        val scaledBitmap = if (width > maxSide || height > maxSide) {
            val ratio = width.toFloat() / height.toFloat()
            val newWidth: Int
            val newHeight: Int
            if (width > height) {
                newWidth = maxSide
                newHeight = (maxSide / ratio).toInt().coerceAtLeast(1)
            } else {
                newHeight = maxSide
                newWidth = (maxSide * ratio).toInt().coerceAtLeast(1)
            }
            Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
        } else {
            bitmap
        }

        val uniqueSuffix = UUID.randomUUID().toString().take(8)
        val file = File(photosDir, "scan-${System.currentTimeMillis()}-$uniqueSuffix.jpg")
        try {
            FileOutputStream(file).use { fos ->
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 85, fos)
                fos.flush()
            }
        } finally {
            if (scaledBitmap !== bitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }

        file.absolutePath
    } catch (_: Exception) {
        ""
    }
}

/**
 * Deletes the stored scan photo file at the specified path if it lives inside scan_photos.
 */
fun deleteScanPhoto(path: String) {
    if (path.isBlank()) return
    try {
        val file = File(path)
        if (file.exists()) {
            file.delete()
        }
    } catch (_: Exception) {
        // Ignore deletion errors
    }
}

data class ScanPhotoStorageStats(
    val fileCount: Int,
    val totalBytes: Long
)

/**
 * Computes the count and total byte size of locally saved scan photos.
 */
fun getScanPhotosStats(context: Context): ScanPhotoStorageStats {
    return try {
        val photosDir = File(context.filesDir, "scan_photos")
        val files = photosDir.listFiles()?.filter { it.isFile }.orEmpty()
        ScanPhotoStorageStats(
            fileCount = files.size,
            totalBytes = files.sumOf { it.length() }
        )
    } catch (_: Exception) {
        ScanPhotoStorageStats(0, 0L)
    }
}

/**
 * Removes all locally saved scan photos while leaving cloud metadata untouched.
 */
fun clearAllScanPhotos(context: Context): Int {
    return try {
        val photosDir = File(context.filesDir, "scan_photos")
        val files = photosDir.listFiles()?.filter { it.isFile }.orEmpty()
        var deleted = 0
        files.forEach { file ->
            if (file.delete()) deleted++
        }
        deleted
    } catch (_: Exception) {
        0
    }
}
