package com.containergate.ocr.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

data class AutoClassifiedBundle(
    val truckPhotoPath: String,
    val container1PhotoPath: String,
    val container2PhotoPath: String?,
    val plateOcr: LicensePlateOcrResult,
    val container1Ocr: ContainerOcrResult,
    val container2Ocr: ContainerOcrResult?
)

class OcrProcessor(private val context: Context) {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val detector by lazy {
        GateObjectDetector(context)
    }

    suspend fun recognizeLinesFromFile(file: File): List<OcrTextLine> {
        if (!file.exists()) return emptyList()
        val image = InputImage.fromFilePath(context, Uri.fromFile(file))
        return extractLines(recognizer.process(image).await())
    }

    private suspend fun recognizeLinesFromBitmap(bitmap: Bitmap): List<OcrTextLine> {
        val image = InputImage.fromBitmap(bitmap, 0)
        return extractLines(recognizer.process(image).await())
    }

    private fun extractLines(result: Text): List<OcrTextLine> {
        val lines = mutableListOf<OcrTextLine>()
        for (block in result.textBlocks) {
            for (line in block.lines) {
                val box = line.boundingBox ?: continue
                lines.add(
                    OcrTextLine(
                        text = line.text,
                        left = box.left,
                        top = box.top,
                        right = box.right,
                        bottom = box.bottom
                    )
                )
            }
        }
        return lines
    }

    suspend fun scanLicensePlate(
        photoFile: File,
        knownPlates: Set<String> = emptySet()
    ): LicensePlateOcrResult = withContext(Dispatchers.Default) {
        if (!photoFile.exists()) return@withContext LicensePlateOcrResult()

        // 1. Optional LiteRT object-detector ROI crop pass (when custom .tflite is bundled)
        if (detector.isModelAvailable) {
            val bmp = OcrImagePreprocessor.decodeForOcr(photoFile)
            if (bmp != null) {
                try {
                    val plateDet = detector.detect(bmp)
                        .firstOrNull { it.label == DetectedLabel.LICENSE_PLATE }
                    if (plateDet != null) {
                        val crop = OcrImagePreprocessor.cropWithPadding(bmp, plateDet.box, 0.12f)
                        try {
                            val cropLines = recognizeLinesFromBitmap(crop)
                            val cropRes = LicensePlateParser.parse(cropLines, knownPlates)
                            if (cropRes.licensePlate.isNotBlank()) return@withContext cropRes
                        } finally {
                            crop.recycle()
                        }
                    }
                } finally {
                    bmp.recycle()
                }
            }
        }

        // 2. Full-frame original pass
        val primaryLines = recognizeLinesFromFile(photoFile)
        val primaryResult = LicensePlateParser.parse(primaryLines, knownPlates)
        if (primaryResult.licensePlate.isNotBlank()) {
            return@withContext primaryResult
        }

        // 3. Contrast-enhanced & sharpened second pass for dark/glare/dirty plates
        val decoded = OcrImagePreprocessor.decodeForOcr(photoFile) ?: return@withContext primaryResult
        try {
            val enhanced = OcrImagePreprocessor.enhanceContrastAndSharpen(decoded)
            try {
                val enhancedLines = recognizeLinesFromBitmap(enhanced)
                val enhancedResult = LicensePlateParser.parse(enhancedLines, knownPlates)
                if (enhancedResult.licensePlate.isNotBlank()) enhancedResult else primaryResult
            } finally {
                enhanced.recycle()
            }
        } finally {
            decoded.recycle()
        }
    }

    suspend fun scanContainer(
        photoFile: File,
        learnedPrefixes: Set<String> = emptySet()
    ): ContainerOcrResult = withContext(Dispatchers.Default) {
        if (!photoFile.exists()) return@withContext ContainerOcrResult()

        var best = ContainerOcrResult()

        // 1. Optional LiteRT detector ROI crop pass (when custom .tflite is bundled)
        if (detector.isModelAvailable) {
            val bmp = OcrImagePreprocessor.decodeForOcr(photoFile)
            if (bmp != null) {
                try {
                    val detections = detector.detect(bmp)
                    val codeDet = detections.firstOrNull { it.label == DetectedLabel.CONTAINER_CODE }
                    val isoDet = detections.firstOrNull { it.label == DetectedLabel.ISO_CODE }
                    val cropLines = mutableListOf<OcrTextLine>()
                    if (codeDet != null) {
                        val crop = OcrImagePreprocessor.cropWithPadding(bmp, codeDet.box, 0.10f)
                        try {
                            cropLines.addAll(recognizeLinesFromBitmap(crop))
                        } finally {
                            crop.recycle()
                        }
                    }
                    if (isoDet != null) {
                        val crop = OcrImagePreprocessor.cropWithPadding(bmp, isoDet.box, 0.12f)
                        try {
                            cropLines.addAll(recognizeLinesFromBitmap(crop))
                        } finally {
                            crop.recycle()
                        }
                    }
                    if (cropLines.isNotEmpty()) {
                        best = ContainerIsoParser.parse(cropLines, learnedPrefixes)
                        if (best.isIsoValid && !best.isoCode.isNullOrBlank()) {
                            return@withContext best
                        }
                    }
                } finally {
                    bmp.recycle()
                }
            }
        }

        // 2. Full-frame original pass
        val primaryLines = recognizeLinesFromFile(photoFile)
        val primary = ContainerIsoParser.parse(primaryLines, learnedPrefixes)
        best = pickBetterContainerResult(best, primary)
        if (best.isIsoValid && !best.isoCode.isNullOrBlank()) {
            return@withContext best
        }

        // 3. Contrast-enhanced & sharpened second pass for rusted/embossed/low-light doors
        val decoded = OcrImagePreprocessor.decodeForOcr(photoFile) ?: return@withContext best
        try {
            val enhanced = OcrImagePreprocessor.enhanceContrastAndSharpen(decoded)
            try {
                val enhancedLines = recognizeLinesFromBitmap(enhanced)
                val enhancedRes = ContainerIsoParser.parse(enhancedLines, learnedPrefixes)
                best = pickBetterContainerResult(best, enhancedRes)
            } finally {
                enhanced.recycle()
            }
        } finally {
            decoded.recycle()
        }

        best
    }

    /**
     * Automatically classifies 1..3 unordered photos into Truck vs Container 1 vs Container 2
     * using LiteRT detections (if bundled) + multi-pass OCR signals so manual slot picking is optional.
     */
    suspend fun classifyAndScanPhotos(
        photos: List<File>,
        knownPlates: Set<String> = emptySet(),
        learnedPrefixes: Set<String> = emptySet()
    ): AutoClassifiedBundle = withContext(Dispatchers.Default) {
        val validFiles = photos.filter { it.exists() }
        if (validFiles.isEmpty()) {
            return@withContext AutoClassifiedBundle(
                truckPhotoPath = "",
                container1PhotoPath = "",
                container2PhotoPath = null,
                plateOcr = LicensePlateOcrResult(),
                container1Ocr = ContainerOcrResult(),
                container2Ocr = null
            )
        }

        data class AnalyzedPhoto(
            val file: File,
            val classification: PhotoClassificationResult
        )

        val analyzed = validFiles.map { file ->
            val detections = if (detector.isModelAvailable) {
                val bmp = OcrImagePreprocessor.decodeForOcr(file)
                if (bmp != null) {
                    try {
                        detector.detect(bmp)
                    } finally {
                        bmp.recycle()
                    }
                } else {
                    emptyList()
                }
            } else {
                emptyList()
            }

            val lines = recognizeLinesFromFile(file)
            var classification = AutoPhotoClassifier.classify(
                lines = lines,
                knownPlates = knownPlates,
                knownContainerPrefixes = learnedPrefixes,
                detections = detections
            )

            // If low confidence on original pass, run enhanced contrast pass
            if (classification.truckScore < 50 && classification.containerScore < 50) {
                val decoded = OcrImagePreprocessor.decodeForOcr(file)
                if (decoded != null) {
                    try {
                        val enhanced = OcrImagePreprocessor.enhanceContrastAndSharpen(decoded)
                        try {
                            val enhancedLines = recognizeLinesFromBitmap(enhanced)
                            val enhancedClass = AutoPhotoClassifier.classify(
                                lines = enhancedLines,
                                knownPlates = knownPlates,
                                knownContainerPrefixes = learnedPrefixes,
                                detections = detections
                            )
                            if (maxOf(enhancedClass.truckScore, enhancedClass.containerScore) >
                                maxOf(classification.truckScore, classification.containerScore)
                            ) {
                                classification = enhancedClass
                            }
                        } finally {
                            enhanced.recycle()
                        }
                    } finally {
                        decoded.recycle()
                    }
                }
            }

            AnalyzedPhoto(file, classification)
        }

        // Assign best Truck photo (highest truckScore - containerScore) when > 1 photo or truck-dominant.
        // Also handle low-light night truck shots (truckScore=0, containerScore=0) paired with a container shot.
        val truckCandidate = when {
            analyzed.size == 1 -> analyzed.firstOrNull { it.classification.kind == PhotoKind.TRUCK }
            else -> analyzed
                .filter { it.classification.truckScore > it.classification.containerScore }
                .maxByOrNull { it.classification.truckScore - it.classification.containerScore }
                ?: analyzed.maxByOrNull { it.classification.truckScore - it.classification.containerScore }
                    ?.takeIf { best ->
                        analyzed.size >= 2 && (
                            best.classification.truckScore > 0 ||
                                (best.classification.containerScore == 0 && analyzed.any { it.classification.containerScore > 0 })
                            )
                    }
        }

        val containerCandidates = analyzed.filter { it !== truckCandidate }.take(2)

        val truckFile = truckCandidate?.file
        val c1Analyzed = containerCandidates.getOrNull(0)
        val c2Analyzed = containerCandidates.getOrNull(1)

        // Run full multi-pass specialized scan on assigned slots for highest accuracy
        val plateOcr = if (truckFile != null) {
            val refined = scanLicensePlate(truckFile, knownPlates)
            if (refined.licensePlate.isNotBlank()) refined else truckCandidate.classification.plateOcr
        } else {
            // Even if single photo is container-dominant, keep any plate found in same wide frame
            analyzed.firstOrNull { it.classification.plateOcr.licensePlate.isNotBlank() }
                ?.classification?.plateOcr ?: LicensePlateOcrResult()
        }

        val c1Ocr = if (c1Analyzed != null) {
            pickBetterContainerResult(
                c1Analyzed.classification.containerOcr,
                scanContainer(c1Analyzed.file, learnedPrefixes)
            )
        } else {
            analyzed.firstOrNull { it.classification.containerOcr.containerNumber.isNotBlank() }
                ?.classification?.containerOcr ?: ContainerOcrResult()
        }

        val c2Ocr = if (c2Analyzed != null) {
            pickBetterContainerResult(
                c2Analyzed.classification.containerOcr,
                scanContainer(c2Analyzed.file, learnedPrefixes)
            )
        } else {
            null
        }

        AutoClassifiedBundle(
            truckPhotoPath = truckFile?.absolutePath.orEmpty(),
            container1PhotoPath = c1Analyzed?.file?.absolutePath.orEmpty(),
            container2PhotoPath = c2Analyzed?.file?.absolutePath,
            plateOcr = plateOcr,
            container1Ocr = c1Ocr,
            container2Ocr = c2Ocr
        )
    }

    private fun pickBetterContainerResult(a: ContainerOcrResult, b: ContainerOcrResult): ContainerOcrResult {
        fun score(r: ContainerOcrResult): Int {
            var s = 0
            if (r.containerNumber.isNotBlank()) s += 30
            if (r.isIsoValid) s += 100
            if (!r.isoCode.isNullOrBlank()) s += 40
            return s
        }
        val winner = if (score(b) > score(a)) b else a
        val other = if (winner === b) a else b
        // Merge ISO code if winner didn't catch ISO code but other pass did
        return if (winner.isoCode.isNullOrBlank() && !other.isoCode.isNullOrBlank()) {
            winner.copy(
                isoCode = other.isoCode,
                sizeFeet = other.sizeFeet,
                containerType = other.containerType
            )
        } else {
            winner
        }
    }
}
