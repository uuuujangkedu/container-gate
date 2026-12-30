package com.containergate.ocr.export

import com.containergate.ocr.data.local.ShiftType
import com.containergate.ocr.data.repository.GateRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.zip.ZipFile

class ShiftDateAndXlsxTest {

    private fun timeAt(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(year, monthZeroBased, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `maps pre-midnight night-shift display time to previous calendar day`() {
        val capturedAt = timeAt(2026, Calendar.DECEMBER, 31, 3, 2)
        val displayPreMidnight = timeAt(2026, Calendar.DECEMBER, 31, 23, 44)
        val displayPostMidnight = timeAt(2026, Calendar.DECEMBER, 31, 3, 28)

        assertEquals(
            "2026-12-30",
            GateRepository.resolveTransactionDate("2026-12-31", ShiftType.MALAM, capturedAt, displayPreMidnight)
        )
        assertEquals(
            "2026-12-31",
            GateRepository.resolveTransactionDate("2026-12-31", ShiftType.MALAM, capturedAt, displayPostMidnight)
        )
    }

    @Test
    fun `writes valid multi-sheet xlsx workbook archive`() {
        val tempFile = File.createTempFile("containergate_test_", ".xlsx")
        try {
            SimpleXlsxWriter.writeWorkbook(
                outputFile = tempFile,
                sheets = listOf(
                    XlsxSheetData(
                        name = "Semua (IN & OUT)",
                        headers = listOf("No", "Nopol", "Kontainer"),
                        rows = listOf(listOf("1", "B9216UIZ", "EGSU1285244")),
                        columnWidths = listOf(6.0, 14.0, 16.0)
                    ),
                    XlsxSheetData(
                        name = "Ringkasan",
                        headers = listOf("Metrik", "Jumlah"),
                        rows = listOf(listOf("Total Truk", "1"))
                    )
                )
            )
            assertTrue(tempFile.exists() && tempFile.length() > 500)
            ZipFile(tempFile).use { zip ->
                assertTrue(zip.getEntry("[Content_Types].xml") != null)
                assertTrue(zip.getEntry("xl/workbook.xml") != null)
                assertTrue(zip.getEntry("xl/styles.xml") != null)
                assertTrue(zip.getEntry("xl/worksheets/sheet1.xml") != null)
                assertTrue(zip.getEntry("xl/worksheets/sheet2.xml") != null)
                val sheet1 = zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).bufferedReader().readText()
                assertTrue(sheet1.contains("B9216UIZ"))
                assertTrue(sheet1.contains("EGSU1285244"))
            }
        } finally {
            tempFile.delete()
        }
    }
}
