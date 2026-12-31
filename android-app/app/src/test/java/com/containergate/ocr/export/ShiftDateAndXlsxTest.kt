package com.containergate.ocr.export

import com.containergate.ocr.data.local.ContainerItemEntity
import com.containergate.ocr.data.local.ContainerSize
import com.containergate.ocr.data.local.ContainerType
import com.containergate.ocr.data.local.DirectionType
import com.containergate.ocr.data.local.GateTransactionEntity
import com.containergate.ocr.data.local.LoadStatus
import com.containergate.ocr.data.local.ShiftType
import com.containergate.ocr.data.local.TransactionWithContainers
import com.containergate.ocr.data.repository.GateRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.zip.ZipFile

class ShiftDateAndXlsxTest {

    @Test
    fun `exports columns starting with no container load size and plate`() {
        assertEquals(
            listOf("No", "No_Kontainer", "Muatan", "Ukuran", "Nopol"),
            ShiftExportManager.EXPORT_HEADERS.take(5)
        )
        val t = timeAt(2026, Calendar.DECEMBER, 30, 22, 15)
        val tx = GateTransactionEntity(
            id = 1L,
            clientTxId = "tx-export-1",
            shiftSessionId = 1L,
            shiftDate = "2026-12-30",
            shiftType = ShiftType.MALAM,
            officerName = "rizki",
            licensePlate = "B9216UIZ",
            direction = DirectionType.IN,
            capturedAtMillis = t,
            displayTimeMillis = t,
            truckPhotoPath = ""
        )
        val item = ContainerItemEntity(
            id = 1L,
            clientItemId = "c-export-1",
            transactionId = 1L,
            sequenceOrder = 1,
            containerNumber = "EGSU1285244",
            isoCode = "45G1",
            sizeFeet = ContainerSize.FT_40,
            containerType = ContainerType.HC,
            loadStatus = LoadStatus.FL,
            isIsoValid = true,
            containerPhotoPath = ""
        )
        val rows = ShiftExportManager.buildFlatRows(listOf(TransactionWithContainers(tx, listOf(item))), false)
        assertEquals(1, rows.size)
        assertEquals(ShiftExportManager.EXPORT_HEADERS.size, rows[0].size)
        assertEquals(listOf("1", "EGSU1285244", "FL", "40'", "B9216UIZ"), rows[0].take(5))
    }

    private fun timeAt(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(year, monthZeroBased, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `maps night-shift 20-08 dates accurately across midnight rollover`() {
        val capturedPostMidnight = timeAt(2026, Calendar.DECEMBER, 31, 3, 2)
        val displayPreMidnight = timeAt(2026, Calendar.DECEMBER, 31, 23, 44)
        val displayPostMidnight = timeAt(2026, Calendar.DECEMBER, 31, 3, 28)

        // Legacy shift created on Dec 31 after midnight: 23:44 steps back to Dec 30, 03:28 stays Dec 31
        assertEquals(
            "2026-12-30",
            GateRepository.resolveTransactionDate("2026-12-31", ShiftType.MALAM, capturedPostMidnight, displayPreMidnight)
        )
        assertEquals(
            "2026-12-31",
            GateRepository.resolveTransactionDate("2026-12-31", ShiftType.MALAM, capturedPostMidnight, displayPostMidnight)
        )

        // Shift started on Dec 30 (20:00-08:00): 23:44 stays Dec 30, 03:28 advances to Dec 31
        assertEquals(
            "2026-12-30",
            GateRepository.resolveTransactionDate("2026-12-30", ShiftType.MALAM, capturedPostMidnight, displayPreMidnight)
        )
        assertEquals(
            "2026-12-31",
            GateRepository.resolveTransactionDate("2026-12-30", ShiftType.MALAM, capturedPostMidnight, displayPostMidnight)
        )

        // Auto shift date at 04:19 on Dec 31 belongs to Shift MALAM starting Dec 30
        val earlyMorning = timeAt(2026, Calendar.DECEMBER, 31, 4, 19)
        assertEquals(ShiftType.MALAM, GateRepository.defaultShiftType(earlyMorning))
        assertEquals("2026-12-30", GateRepository.defaultShiftDate(earlyMorning))
        assertEquals(ShiftType.PAGI, GateRepository.defaultShiftType(timeAt(2026, Calendar.DECEMBER, 31, 8, 5)))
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
