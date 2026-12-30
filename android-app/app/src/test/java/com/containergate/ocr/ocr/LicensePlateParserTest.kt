package com.containergate.ocr.ocr

import org.junit.Assert.assertEquals
import org.junit.Test

class LicensePlateParserTest {

    @Test
    fun `extracts B 9216 UIZ and ignores cabin numbers brand text and tax date`() {
        val lines = listOf(
            OcrTextLine(text = "HINO", left = 120, top = 60, right = 260, bottom = 100),
            OcrTextLine(text = "500", left = 300, top = 65, right = 380, bottom = 100),
            OcrTextLine(text = "08", left = 40, top = 130, right = 90, bottom = 170),
            OcrTextLine(text = "B 9216 UIZ", left = 140, top = 240, right = 420, bottom = 290),
            OcrTextLine(text = "08.28", left = 230, top = 295, right = 330, bottom = 320)
        )

        val result = LicensePlateParser.parse(lines)
        assertEquals("B 9216 UIZ", result.licensePlate)
    }

    @Test
    fun `corrects confusable characters by TNKB position`() {
        val lines = listOf(
            OcrTextLine(text = "8", left = 100, top = 200, right = 140, bottom = 250),
            OcrTextLine(text = "92I6", left = 160, top = 202, right = 290, bottom = 252),
            OcrTextLine(text = "U1Z", left = 310, top = 200, right = 410, bottom = 250),
            OcrTextLine(text = "11.27", left = 210, top = 260, right = 300, bottom = 285)
        )

        val result = LicensePlateParser.parse(lines)
        assertEquals("B 9216 UIZ", result.licensePlate)
    }

    @Test
    fun `parses two-letter regional code TNKB`() {
        val lines = listOf(
            OcrTextLine(text = "ISUZU", left = 80, top = 40, right = 200, bottom = 80),
            OcrTextLine(text = "BK 8412 XY", left = 100, top = 180, right = 380, bottom = 230),
            OcrTextLine(text = "04.29", left = 200, top = 235, right = 290, bottom = 260)
        )

        val result = LicensePlateParser.parse(lines)
        assertEquals("BK 8412 XY", result.licensePlate)
    }
}
