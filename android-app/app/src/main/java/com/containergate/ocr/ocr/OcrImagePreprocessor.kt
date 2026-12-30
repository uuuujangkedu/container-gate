package com.containergate.ocr.ocr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import java.io.File

/**
 * Lightweight on-device image preprocessing for difficult gate lighting
 * (night glare, low contrast, rusted/embossed container doors, dirty plates).
 */
object OcrImagePreprocessor {

    fun decodeForOcr(file: File, maxEdgePx: Int = 1400): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while ((bounds.outWidth / sample) > maxEdgePx * 2 || (bounds.outHeight / sample) > maxEdgePx * 2) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null

        val maxDim = maxOf(decoded.width, decoded.height)
        if (maxDim <= maxEdgePx) return decoded
        val ratio = maxEdgePx.toFloat() / maxDim.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * ratio).toInt().coerceAtLeast(1),
            (decoded.height * ratio).toInt().coerceAtLeast(1),
            true
        )
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    /**
     * Produces a contrast-stretched grayscale + lightly sharpened bitmap to recover
     * low-contrast stencil lettering and faded license plates before ML Kit second pass.
     */
    fun enhanceContrastAndSharpen(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val luma = IntArray(w * h)
        val hist = IntArray(256)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val y = ((77 * r + 150 * g + 29 * b) shr 8).coerceIn(0, 255)
            luma[i] = y
            hist[y]++
        }

        // Percentile 2%..98% contrast stretch
        val total = pixels.size
        val lowCut = (total * 0.02f).toInt()
        val highCut = (total * 0.98f).toInt()
        var acc = 0
        var minY = 0
        var maxY = 255
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= lowCut) {
                minY = v
                break
            }
        }
        acc = 0
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= highCut) {
                maxY = v
                break
            }
        }
        val span = (maxY - minY).coerceAtLeast(1)

        val stretched = IntArray(w * h)
        for (i in luma.indices) {
            stretched[i] = (((luma[i] - minY) * 255) / span).coerceIn(0, 255)
        }

        // Lightweight 3x3 sharpening kernel on stretched luminance
        val outPixels = IntArray(w * h)
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                val idx = rowOff + x
                val v = if (x == 0 || x == w - 1 || y == 0 || y == h - 1) {
                    stretched[idx]
                } else {
                    val center = stretched[idx] * 5
                    val neighbors = stretched[idx - 1] + stretched[idx + 1] +
                        stretched[idx - w] + stretched[idx + w]
                    (center - neighbors).coerceIn(0, 255)
                }
                outPixels[idx] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }

        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun cropWithPadding(source: Bitmap, box: Rect, paddingRatio: Float = 0.08f): Bitmap {
        val padX = (box.width() * paddingRatio).toInt()
        val padY = (box.height() * paddingRatio).toInt()
        val left = (box.left - padX).coerceIn(0, source.width - 1)
        val top = (box.top - padY).coerceIn(0, source.height - 1)
        val right = (box.right + padX).coerceIn(left + 1, source.width)
        val bottom = (box.bottom + padY).coerceIn(top + 1, source.height)
        return Bitmap.createBitmap(source, left, top, right - left, bottom - top)
    }
}
