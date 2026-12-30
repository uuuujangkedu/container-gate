package com.containergate.ocr.ocr

import com.containergate.ocr.data.local.ContainerSize
import com.containergate.ocr.data.local.ContainerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContainerIsoParserTest {

    @Test
    fun `merges horizontal text across vertical door locking bar and validates ISO 6346`() {
        val lines = listOf(
            OcrTextLine(text = "EGSU", left = 100, top = 200, right = 260, bottom = 250),
            OcrTextLine(text = "1285244", left = 330, top = 205, right = 540, bottom = 252),
            OcrTextLine(text = "45G1", left = 330, top = 280, right = 450, bottom = 325)
        )

        val result = ContainerIsoParser.parse(lines)
        assertEquals("EGSU1285244", result.containerNumber)
        assertTrue(result.isIsoValid)
        assertEquals("45G1", result.isoCode)
        assertEquals(ContainerSize.FT_40, result.sizeFeet)
        assertEquals(ContainerType.HC, result.containerType)
    }

    @Test
    fun `maps 22G1 ISO code to 20 feet container`() {
        val lines = listOf(
            OcrTextLine(text = "EGSU 128524 4", left = 80, top = 120, right = 420, bottom = 165),
            OcrTextLine(text = "22G1", left = 200, top = 190, right = 310, bottom = 230)
        )

        val result = ContainerIsoParser.parse(lines)
        assertEquals("EGSU1285244", result.containerNumber)
        assertTrue(result.isIsoValid)
        assertEquals("22G1", result.isoCode)
        assertEquals(ContainerSize.FT_20, result.sizeFeet)
        assertEquals(ContainerType.DRY, result.containerType)
    }

    @Test
    fun `maps specialized ISO codes to RFR OT FR and TNK types`() {
        assertEquals(ContainerType.RFR, ContainerIsoParser.inferTypeFromIsoCode("45R1"))
        assertEquals(ContainerSize.FT_40, ContainerIsoParser.inferSizeFromIsoCode("45R1"))

        assertEquals(ContainerType.RFR, ContainerIsoParser.inferTypeFromIsoCode("22R1"))
        assertEquals(ContainerSize.FT_20, ContainerIsoParser.inferSizeFromIsoCode("22R1"))

        assertEquals(ContainerType.OT, ContainerIsoParser.inferTypeFromIsoCode("42U1"))
        assertEquals(ContainerType.FR, ContainerIsoParser.inferTypeFromIsoCode("22P1"))
        assertEquals(ContainerType.TNK, ContainerIsoParser.inferTypeFromIsoCode("22T6"))
        assertEquals(ContainerType.DRY, ContainerIsoParser.inferTypeFromIsoCode("42G1"))
        assertEquals(ContainerType.HC, ContainerIsoParser.inferTypeFromIsoCode("L5G1"))
    }

    @Test
    fun `normalizes OCR confusables and still validates ISO check digit`() {
        val lines = listOf(
            OcrTextLine(text = "EG5U", left = 50, top = 100, right = 180, bottom = 140),
            OcrTextLine(text = "I2B5244", left = 230, top = 102, right = 440, bottom = 142),
            OcrTextLine(text = "L5G1", left = 230, top = 170, right = 340, bottom = 205)
        )

        val result = ContainerIsoParser.parse(lines)
        assertEquals("EGSU1285244", result.containerNumber)
        assertTrue(result.isIsoValid)
        assertEquals("L5G1", result.isoCode)
        assertEquals(ContainerSize.FT_40, result.sizeFeet)
    }

    @Test
    fun `supports vertical stacked container code fallback`() {
        val lines = listOf(
            OcrTextLine(text = "EGSU", left = 100, top = 100, right = 220, bottom = 140),
            OcrTextLine(text = "128524", left = 100, top = 160, right = 260, bottom = 200),
            OcrTextLine(text = "4", left = 100, top = 220, right = 140, bottom = 260)
        )

        val result = ContainerIsoParser.parse(lines)
        assertEquals("EGSU1285244", result.containerNumber)
        assertTrue(result.isIsoValid)
    }

    @Test
    fun `flags invalid check digit cleanly`() {
        assertTrue(ContainerIsoParser.isValidIso6346("EGSU1285244"))
        assertFalse(ContainerIsoParser.isValidIso6346("EGSU1285249"))
    }
}
