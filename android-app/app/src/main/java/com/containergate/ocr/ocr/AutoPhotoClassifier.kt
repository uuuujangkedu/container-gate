package com.containergate.ocr.ocr

enum class PhotoKind {
    TRUCK,
    CONTAINER,
    UNKNOWN
}

data class PhotoClassificationResult(
    val kind: PhotoKind,
    val truckScore: Int,
    val containerScore: Int,
    val plateOcr: LicensePlateOcrResult,
    val containerOcr: ContainerOcrResult
)

/**
 * Classifies whether a captured or gallery photo depicts a Truck (TNKB license plate)
 * or a Container (ISO 6346 code + ISO size/type) so slot selection becomes optional.
 */
object AutoPhotoClassifier {

    private val TAX_DATE_REGEX = Regex("""\b\d{2}[.\-/]\d{2}\b""")
    private val CONTAINER_KEYWORDS = listOf("MAX GROSS", "TARE", "NET", "PAYLOAD", "CU.CAP", "CU CAP", "MGW")
    private val TRUCK_KEYWORDS = listOf("HINO", "ISUZU", "FUSO", "MITSUBISHI", "MERCEDES", "VOLVO", "SCANIA", "QUESTER", "GIGA")

    fun classify(
        lines: List<OcrTextLine>,
        knownPlates: Set<String> = emptySet(),
        knownContainerPrefixes: Set<String> = emptySet(),
        detections: List<GateDetection> = emptyList()
    ): PhotoClassificationResult {
        val plateRes = LicensePlateParser.parse(lines, knownPlates)
        val containerRes = ContainerIsoParser.parse(lines, knownContainerPrefixes)

        val upperAll = lines.joinToString(" ") { it.text }.uppercase()

        var truckScore = 0
        var containerScore = 0

        // 1. Signals from LiteRT object detector (when custom .tflite is bundled)
        detections.forEach { det ->
            when (det.label) {
                DetectedLabel.LICENSE_PLATE -> truckScore += (det.confidence * 100).toInt()
                DetectedLabel.CONTAINER_CODE -> containerScore += (det.confidence * 100).toInt()
                DetectedLabel.ISO_CODE -> containerScore += (det.confidence * 60).toInt()
            }
        }

        // 2. Signals from container OCR
        if (containerRes.containerNumber.isNotBlank()) {
            containerScore += if (containerRes.isIsoValid) 95 else 45
        }
        if (!containerRes.isoCode.isNullOrBlank()) {
            containerScore += 55
        }
        if (CONTAINER_KEYWORDS.any { upperAll.contains(it) }) {
            containerScore += 30
        }

        // 3. Signals from license plate OCR
        if (plateRes.licensePlate.isNotBlank()) {
            truckScore += 75
            if (plateRes.licensePlate in knownPlates) truckScore += 20
        }
        if (TAX_DATE_REGEX.containsMatchIn(upperAll)) {
            truckScore += 35
        }
        if (TRUCK_KEYWORDS.any { upperAll.contains(it) }) {
            truckScore += 25
        }

        val kind = when {
            containerScore == 0 && truckScore == 0 -> PhotoKind.UNKNOWN
            containerScore >= truckScore -> PhotoKind.CONTAINER
            else -> PhotoKind.TRUCK
        }

        return PhotoClassificationResult(
            kind = kind,
            truckScore = truckScore,
            containerScore = containerScore,
            plateOcr = plateRes,
            containerOcr = containerRes
        )
    }
}
