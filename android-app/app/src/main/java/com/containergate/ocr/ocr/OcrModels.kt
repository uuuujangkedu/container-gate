package com.containergate.ocr.ocr

import com.containergate.ocr.data.local.ContainerSize
import com.containergate.ocr.data.local.ContainerType

data class OcrTextLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerY: Float
        get() = (top + bottom) / 2f

    val height: Float
        get() = (bottom - top).coerceAtLeast(1).toFloat()
}

data class ContainerOcrResult(
    val containerNumber: String = "",
    val isoCode: String? = null,
    val sizeFeet: String = ContainerSize.FT_40,
    val containerType: String = ContainerType.DRY,
    val isIsoValid: Boolean = false,
    val rawText: String = ""
)

data class LicensePlateOcrResult(
    val licensePlate: String = "",
    val rawText: String = ""
)
