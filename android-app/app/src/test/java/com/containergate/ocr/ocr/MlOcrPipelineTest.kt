package com.containergate.ocr.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MlOcrPipelineTest {

    @Test
    fun `beam search repairs single visually confusable digit using ISO 6346 check digit`() {
        // '8' misread as '0' in serial number -> EGSU1205244 should repair to EGSU1285244
        val lines = listOf(
            OcrTextLine(text = "EGSU", left = 100, top = 200, right = 240, bottom = 245),
            OcrTextLine(text = "1205244", left = 310, top = 202, right = 520, bottom = 247),
            OcrTextLine(text = "45G1", left = 310, top = 270, right = 420, bottom = 310)
        )

        val result = ContainerIsoParser.parse(lines)
        assertEquals("EGSU1285244", result.containerNumber)
        assertTrue(result.isIsoValid)
    }

    @Test
    fun `beam search repairs visually confusable owner prefix letter using BIC prior`() {
        // 'G' misread as 'C' -> ECSU1285244 repairs to known BIC prefix EGSU1285244
        val lines = listOf(
            OcrTextLine(text = "ECSU1285244", left = 100, top = 120, right = 440, bottom = 165)
        )

        val result = ContainerIsoParser.parse(lines)
        assertEquals("EGSU1285244", result.containerNumber)
        assertTrue(result.isIsoValid)
    }

    @Test
    fun `beam search repairs equipment category V misread for U`() {
        val lines = listOf(
            OcrTextLine(text = "EGSV 128524 4", left = 100, top = 120, right = 440, bottom = 165)
        )

        val result = ContainerIsoParser.parse(lines)
        assertEquals("EGSU1285244", result.containerNumber)
        assertTrue(result.isIsoValid)
    }

    @Test
    fun `fleet memory snaps single confusable digit in recurring truck plate`() {
        val knownFleet = setOf("B9216UIZ", "L8812AB", "BK8412XY")
        val lines = listOf(
            OcrTextLine(text = "B 9218 UIZ", left = 100, top = 200, right = 380, bottom = 250),
            OcrTextLine(text = "08.28", left = 190, top = 255, right = 280, bottom = 280)
        )

        val result = LicensePlateParser.parse(lines, knownPlates = knownFleet)
        assertEquals("B9216UIZ", result.licensePlate)
    }

    @Test
    fun `fleet memory stays conservative when two fleet plates are equally close`() {
        val ambiguousFleet = setOf("B9216UIZ", "B9210UIZ")
        val result = LicensePlateParser.snapToKnownFleetPlate("B9218UIZ", ambiguousFleet)
        assertEquals("B9218UIZ", result)
    }

    @Test
    fun `auto photo classifier distinguishes container photo from truck photo`() {
        val containerLines = listOf(
            OcrTextLine(text = "EGSU", left = 80, top = 100, right = 220, bottom = 145),
            OcrTextLine(text = "1285244", left = 290, top = 102, right = 500, bottom = 147),
            OcrTextLine(text = "45G1", left = 290, top = 170, right = 400, bottom = 210),
            OcrTextLine(text = "MAX GROSS", left = 80, top = 260, right = 260, bottom = 290)
        )
        val truckLines = listOf(
            OcrTextLine(text = "HINO", left = 100, top = 50, right = 240, bottom = 90),
            OcrTextLine(text = "B 9216 UIZ", left = 120, top = 210, right = 410, bottom = 260),
            OcrTextLine(text = "08.28", left = 210, top = 265, right = 300, bottom = 290)
        )

        val cClass = AutoPhotoClassifier.classify(containerLines)
        val tClass = AutoPhotoClassifier.classify(truckLines)

        assertEquals(PhotoKind.CONTAINER, cClass.kind)
        assertEquals("EGSU1285244", cClass.containerOcr.containerNumber)
        assertEquals(PhotoKind.TRUCK, tClass.kind)
        assertEquals("B9216UIZ", tClass.plateOcr.licensePlate)
    }
}
