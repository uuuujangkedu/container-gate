package com.containergate.ocr.export

import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.core.content.FileProvider
import com.containergate.ocr.data.local.ContainerSize
import com.containergate.ocr.data.local.DirectionType
import com.containergate.ocr.data.local.LoadStatus
import com.containergate.ocr.data.local.ShiftSessionEntity
import com.containergate.ocr.data.local.ShiftType
import com.containergate.ocr.data.local.TransactionWithContainers
import com.containergate.ocr.data.remote.SyncApiService
import com.containergate.ocr.data.repository.GateRepository
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.Calendar

enum class ExportDirectionFilter(val label: String, val fileTag: String) {
    BOTH("Keduanya (IN & OUT)", "in_out"),
    IN_ONLY("Masuk (IN) Saja", "in"),
    OUT_ONLY("Keluar (OUT) Saja", "out")
}

enum class ExportFormat(val label: String, val ext: String, val mimeType: String) {
    XLSX(
        "Excel (.xlsx)",
        "xlsx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    ),
    CSV("CSV (.csv)", "csv", "text/csv")
}

class ShiftExportManager(private val context: Context) {

    fun exportAndShare(
        shift: ShiftSessionEntity,
        transactions: List<TransactionWithContainers>,
        directionFilter: ExportDirectionFilter = ExportDirectionFilter.BOTH,
        format: ExportFormat = ExportFormat.XLSX
    ): File? {
        val filtered = when (directionFilter) {
            ExportDirectionFilter.BOTH -> transactions
            ExportDirectionFilter.IN_ONLY -> transactions.filter { it.transaction.direction == DirectionType.IN }
            ExportDirectionFilter.OUT_ONLY -> transactions.filter { it.transaction.direction == DirectionType.OUT }
        }.sortedWith(
            compareBy<TransactionWithContainers> { it.transaction.shiftDate }
                .thenBy { SyncApiService.formatDisplayTime(it.transaction.displayTimeMillis) }
                .thenBy { it.transaction.id }
        )

        if (filtered.isEmpty()) return null

        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        val exportDir = File(baseDir, "exports").apply { mkdirs() }
        val fileName = "containergate_${shift.shiftDate}_${shift.shiftType.lowercase()}_${directionFilter.fileTag}.${format.ext}"
        val outFile = File(exportDir, fileName)

        when (format) {
            ExportFormat.XLSX -> writeXlsxFile(outFile, filtered, directionFilter)
            ExportFormat.CSV -> writeCsvFile(outFile, filtered)
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_SUBJECT,
                "Rekap Shift ${shift.shiftDate} (${shift.shiftType}) - ${directionFilter.label}"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Bagikan / Simpan ${format.label}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        return outFile
    }

    private fun writeXlsxFile(
        outFile: File,
        filtered: List<TransactionWithContainers>,
        directionFilter: ExportDirectionFilter
    ) {
        val sheets = mutableListOf<XlsxSheetData>()
        when (directionFilter) {
            ExportDirectionFilter.BOTH -> {
                sheets.add(buildDataSheet("Semua (IN & OUT)", filtered))
                sheets.add(buildDataSheet("Masuk (IN)", filtered.filter { it.transaction.direction == DirectionType.IN }))
                sheets.add(buildDataSheet("Keluar (OUT)", filtered.filter { it.transaction.direction == DirectionType.OUT }))
            }

            ExportDirectionFilter.IN_ONLY -> {
                sheets.add(buildDataSheet("Masuk (IN)", filtered))
            }

            ExportDirectionFilter.OUT_ONLY -> {
                sheets.add(buildDataSheet("Keluar (OUT)", filtered))
            }
        }
        sheets.add(buildSummarySheet(filtered))
        SimpleXlsxWriter.writeWorkbook(outFile, sheets)
    }

    private fun buildDataSheet(name: String, list: List<TransactionWithContainers>): XlsxSheetData {
        val widths = listOf(
            15.0, 8.0, 8.0, 13.0,
            6.0, 7.0, 13.0, 24.0,
            13.0, 18.0, 10.0, 9.0,
            12.0, 8.0, 5.0, 14.0,
            12.0, 24.0
        )
        val rows = buildFlatRows(list, includeDayDivider = true)
        return XlsxSheetData(name = name, headers = EXPORT_HEADERS, rows = rows, columnWidths = widths)
    }

    private fun buildSummarySheet(list: List<TransactionWithContainers>): XlsxSheetData {
        val inContainers = list.filter { it.transaction.direction == DirectionType.IN }.flatMap { it.containers }
        val outContainers = list.filter { it.transaction.direction == DirectionType.OUT }.flatMap { it.containers }
        val all = inContainers + outContainers

        val in20 = inContainers.count { it.sizeFeet == ContainerSize.FT_20 }
        val in40 = inContainers.count { it.sizeFeet == ContainerSize.FT_40 }
        val out20 = outContainers.count { it.sizeFeet == ContainerSize.FT_20 }
        val out40 = outContainers.count { it.sizeFeet == ContainerSize.FT_40 }
        val fl = all.count { it.loadStatus == LoadStatus.FL }
        val mt = all.count { it.loadStatus == LoadStatus.MT }

        val firstShiftType = list.firstOrNull()?.transaction?.shiftType ?: ShiftType.PAGI
        val datesCovered = list.map { it.transaction.shiftDate }.distinct().sorted().joinToString(" -> ")

        return XlsxSheetData(
            name = "Ringkasan",
            headers = listOf("Metrik", "Nilai"),
            rows = listOf(
                listOf("Shift", GateRepository.shiftLabel(firstShiftType)),
                listOf("Tanggal Tercakup", datesCovered),
                listOf("Total Truk", list.size.toString()),
                listOf("Total Box Kontainer", all.size.toString()),
                listOf("IN Total (Box)", inContainers.size.toString()),
                listOf("IN 20'", in20.toString()),
                listOf("IN 40'", in40.toString()),
                listOf("OUT Total (Box)", outContainers.size.toString()),
                listOf("OUT 20'", out20.toString()),
                listOf("OUT 40'", out40.toString()),
                listOf("Total 20'", (in20 + out20).toString()),
                listOf("Total 40'", (in40 + out40).toString()),
                listOf("Full (FL)", fl.toString()),
                listOf("Empty (MT)", mt.toString())
            ),
            columnWidths = listOf(24.0, 28.0)
        )
    }

    private fun writeCsvFile(outFile: File, filtered: List<TransactionWithContainers>) {
        val sb = StringBuilder()
        sb.appendLine(EXPORT_HEADERS.joinToString(","))
        buildFlatRows(filtered, includeDayDivider = false).forEach { row ->
            sb.appendLine(row.joinToString(",") { csvEscape(it) })
        }
        FileOutputStream(outFile).use { fos ->
            fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            fos.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
        }
    }

    private fun csvEscape(value: String): String {
        return if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    companion object {
        val EXPORT_HEADERS: List<String> = listOf(
            "No_Kontainer", "Muatan", "Ukuran", "Nopol",
            "Arah", "Jam", "Tanggal_Aktual", "Keterangan_Hari",
            "Tanggal_Shift", "Shift", "Tipe", "Kode_ISO",
            "Valid_ISO", "Urutan", "No", "Petugas",
            "Status_Sync", "Waktu_Capture"
        )

        fun buildFlatRows(
            list: List<TransactionWithContainers>,
            includeDayDivider: Boolean
        ): List<List<String>> {
            val rows = mutableListOf<List<String>>()
            var rowNo = 1
            var lastActualDate: String? = null

            for (txWithItems in list) {
                val tx = txWithItems.transaction
                val displayTime = SyncApiService.formatDisplayTime(tx.displayTimeMillis)
                val capturedIso = SyncApiService.formatIso8601(tx.capturedAtMillis)
                val dispHour = Calendar.getInstance().apply { timeInMillis = tx.displayTimeMillis }.get(Calendar.HOUR_OF_DAY)
                val isNextDay = tx.shiftType == ShiftType.MALAM && dispHour < 8
                val shiftStartDate = if (isNextDay) GateRepository.addDays(tx.shiftDate, -1) else tx.shiftDate
                val shiftLabel = GateRepository.shiftLabel(tx.shiftType)
                val dayNote = if (isNextDay) "Ganti Hari (+1)" else "Hari Shift"

                if (includeDayDivider && lastActualDate != null && tx.shiftDate != lastActualDate) {
                    rows.add(
                        listOf(
                            "--- GANTI HARI: ${tx.shiftDate} ---", "", "", "",
                            "", "00:00", tx.shiftDate, "Ganti Hari (+1)",
                            shiftStartDate, shiftLabel, "", "",
                            "", "", "", "",
                            "", ""
                        )
                    )
                }
                lastActualDate = tx.shiftDate

                val items = txWithItems.sortedContainers

                if (items.isEmpty()) {
                    rows.add(
                        listOf(
                            "", "", "", tx.licensePlate,
                            tx.direction, displayTime, tx.shiftDate, dayNote,
                            shiftStartDate, shiftLabel, "", "",
                            "", "", (rowNo++).toString(), tx.officerName,
                            tx.syncStatus, capturedIso
                        )
                    )
                } else {
                    for (item in items) {
                        rows.add(
                            listOf(
                                item.containerNumber,
                                item.loadStatus,
                                item.sizeFeet,
                                tx.licensePlate,
                                tx.direction,
                                displayTime,
                                tx.shiftDate,
                                dayNote,
                                shiftStartDate,
                                shiftLabel,
                                item.containerType,
                                item.isoCode.orEmpty(),
                                if (item.isIsoValid) "VALID" else "CEK_MANUAL",
                                item.sequenceOrder.toString(),
                                (rowNo++).toString(),
                                tx.officerName,
                                tx.syncStatus,
                                capturedIso
                            )
                        )
                    }
                }
            }
            return rows
        }
    }
}
