package com.containergate.ocr.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class PrivatePhotoStorage(private val context: Context) {

    fun getPhotoDir(): File {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
        val dir = File(baseDir, "gate_photos")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val noMedia = File(dir, ".nomedia")
        if (!noMedia.exists()) {
            noMedia.createNewFile()
        }
        return dir
    }

    fun createTempCaptureFile(prefix: String): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val shortId = UUID.randomUUID().toString().take(6)
        return File(getPhotoDir(), "${prefix}_${stamp}_${shortId}.jpg")
    }

    /**
     * Copies a selected gallery image Uri into private gate_photos/ storage and compresses it
     * using the same pipeline (max 1600px, JPEG 80%, EXIF-normalized, no watermark).
     */
    fun importFromUri(uri: Uri, prefix: String): File? {
        val target = createTempCaptureFile(prefix)
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            } ?: return null

            if (!target.exists() || target.length() == 0L) {
                target.delete()
                return null
            }
            compressAndNormalizeInPlace(target)
        } catch (_: Exception) {
            if (target.exists()) target.delete()
            null
        }
    }

    /**
     * Compresses a captured JPEG in-place to max 1600px on the longest edge and 80% JPEG quality,
     * applying EXIF orientation without adding any watermark.
     */
    fun compressAndNormalizeInPlace(file: File): File {
        if (!file.exists()) return file

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return file

        var sampleSize = 1
        while ((rawW / sampleSize) > MAX_EDGE_PX * 2 || (rawH / sampleSize) > MAX_EDGE_PX * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return file

        val oriented = applyExifOrientation(decoded, file.absolutePath)
        if (oriented !== decoded) decoded.recycle()

        val scaled = scaleDownIfNeeded(oriented, MAX_EDGE_PX)
        if (scaled !== oriented) oriented.recycle()

        val tempOut = File(file.parentFile, "${file.name}.tmp")
        FileOutputStream(tempOut).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.flush()
        }
        scaled.recycle()

        if (tempOut.exists() && tempOut.length() > 0) {
            file.delete()
            tempOut.renameTo(file)
        }
        return file
    }

    fun getUriForFile(file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun deletePhotoIfExists(path: String?) {
        if (path.isNullOrBlank()) return
        val file = File(path)
        if (file.exists()) {
            file.delete()
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, path: String): Bitmap {
        val orientation = try {
            ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val maxCurrent = maxOf(bitmap.width, bitmap.height)
        if (maxCurrent <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / maxCurrent.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    companion object {
        private const val MAX_EDGE_PX = 1600
        private const val JPEG_QUALITY = 80
    }
}
