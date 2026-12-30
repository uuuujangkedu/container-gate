package com.containergate.ocr.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min

enum class DetectedLabel(val classId: Int) {
    LICENSE_PLATE(0),
    CONTAINER_CODE(1),
    ISO_CODE(2)
}

data class GateDetection(
    val label: DetectedLabel,
    val confidence: Float,
    val box: Rect
)

/**
 * Drop-in LiteRT (TensorFlow Lite) YOLO11n/YOLOv8n object detector.
 *
 * Automatically activates once `app/src/main/assets/containergate_detector.tflite`
 * (trained via `ml-pipeline/train_yolo_tflite.py`) is bundled into the app.
 * When no custom `.tflite` asset is present yet, cleanly reports `isModelAvailable = false`
 * so `OcrProcessor` and `AutoPhotoClassifier` seamlessly use the multi-pass ML Kit pipeline.
 */
class GateObjectDetector(private val context: Context) {

    private var interpreter: Interpreter? = null
    private var initAttempted = false

    val isModelAvailable: Boolean
        get() {
            ensureInitialized()
            return interpreter != null
        }

    private fun ensureInitialized() {
        if (initAttempted) return
        initAttempted = true
        try {
            val assets = context.assets.list("") ?: emptyArray()
            if (MODEL_ASSET_NAME !in assets) return
            val modelBuffer = loadModelFile(MODEL_ASSET_NAME)
            val options = Interpreter.Options().apply {
                setNumThreads(4)
            }
            interpreter = Interpreter(modelBuffer, options)
        } catch (_: Throwable) {
            interpreter = null
        }
    }

    private fun loadModelFile(assetName: String): MappedByteBuffer {
        val afd = context.assets.openFd(assetName)
        FileInputStream(afd.fileDescriptor).use { fis ->
            val channel = fis.channel
            return channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
        }
    }

    fun detect(bitmap: Bitmap, confidenceThreshold: Float = 0.35f): List<GateDetection> {
        ensureInitialized()
        val tflite = interpreter ?: return emptyList()

        return try {
            val resized = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
            val inputBuffer = bitmapToFloatBuffer(resized)
            if (resized !== bitmap) resized.recycle()

            val outShape = tflite.getOutputTensor(0).shape()
            // Expect [1, channels, numBoxes] (Ultralytics default: [1, 7, 8400])
            if (outShape.size != 3) return emptyList()
            val d1 = outShape[1]
            val d2 = outShape[2]
            val output = Array(1) { Array(d1) { FloatArray(d2) } }

            tflite.run(inputBuffer, output)

            decodeYoloOutput(
                tensor = output[0],
                origWidth = bitmap.width,
                origHeight = bitmap.height,
                confThreshold = confidenceThreshold
            )
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun bitmapToFloatBuffer(bitmap: Bitmap): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(4 * INPUT_SIZE * INPUT_SIZE * 3)
            .order(ByteOrder.nativeOrder())
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        for (p in pixels) {
            buffer.putFloat(((p shr 16) and 0xFF) / 255f)
            buffer.putFloat(((p shr 8) and 0xFF) / 255f)
            buffer.putFloat((p and 0xFF) / 255f)
        }
        buffer.rewind()
        return buffer
    }

    private fun decodeYoloOutput(
        tensor: Array<FloatArray>,
        origWidth: Int,
        origHeight: Int,
        confThreshold: Float
    ): List<GateDetection> {
        val channels = 4 + NUM_CLASSES
        val transposed = tensor.size == channels
        val numBoxes = if (transposed) tensor[0].size else tensor.size
        val featDim = if (transposed) tensor.size else tensor[0].size
        if (featDim < channels) return emptyList()

        val rawDetections = mutableListOf<GateDetection>()
        for (i in 0 until numBoxes) {
            val cx = if (transposed) tensor[0][i] else tensor[i][0]
            val cy = if (transposed) tensor[1][i] else tensor[i][1]
            val bw = if (transposed) tensor[2][i] else tensor[i][2]
            val bh = if (transposed) tensor[3][i] else tensor[i][3]

            var bestClass = -1
            var bestScore = confThreshold
            for (c in 0 until NUM_CLASSES) {
                val score = if (transposed) tensor[4 + c][i] else tensor[i][4 + c]
                if (score > bestScore) {
                    bestScore = score
                    bestClass = c
                }
            }
            if (bestClass < 0) continue

            val label = DetectedLabel.entries.firstOrNull { it.classId == bestClass } ?: continue
            val normScale = if (cx <= 2f && cy <= 2f && bw <= 2f && bh <= 2f) 1f else (1f / INPUT_SIZE)
            val left = ((cx - bw / 2f) * normScale * origWidth).toInt().coerceIn(0, origWidth - 1)
            val top = ((cy - bh / 2f) * normScale * origHeight).toInt().coerceIn(0, origHeight - 1)
            val right = ((cx + bw / 2f) * normScale * origWidth).toInt().coerceIn(left + 1, origWidth)
            val bottom = ((cy + bh / 2f) * normScale * origHeight).toInt().coerceIn(top + 1, origHeight)

            rawDetections.add(
                GateDetection(
                    label = label,
                    confidence = bestScore,
                    box = Rect(left, top, right, bottom)
                )
            )
        }

        return applyNms(rawDetections, iouThreshold = 0.45f)
    }

    private fun applyNms(detections: List<GateDetection>, iouThreshold: Float): List<GateDetection> {
        val sorted = detections.sortedByDescending { it.confidence }.toMutableList()
        val kept = mutableListOf<GateDetection>()
        while (sorted.isNotEmpty()) {
            val best = sorted.removeAt(0)
            kept.add(best)
            sorted.removeAll { other ->
                other.label == best.label && computeIoU(best.box, other.box) > iouThreshold
            }
        }
        return kept
    }

    private fun computeIoU(a: Rect, b: Rect): Float {
        val interLeft = max(a.left, b.left)
        val interTop = max(a.top, b.top)
        val interRight = min(a.right, b.right)
        val interBottom = min(a.bottom, b.bottom)
        val interArea = max(0, interRight - interLeft) * max(0, interBottom - interTop)
        if (interArea <= 0) return 0f
        val unionArea = (a.width() * a.height()) + (b.width() * b.height()) - interArea
        return if (unionArea <= 0) 0f else interArea.toFloat() / unionArea.toFloat()
    }

    companion object {
        const val MODEL_ASSET_NAME = "containergate_detector.tflite"
        private const val INPUT_SIZE = 640
        private const val NUM_CLASSES = 3
    }
}
