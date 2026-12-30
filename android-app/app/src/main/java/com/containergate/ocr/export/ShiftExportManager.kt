package com.containergate.ocr.export

import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.core.content.FileProvider
import com.containergate.ocr.data.local.ShiftSessionEntity
import com.containergate.ocr.data.local.TransactionWithContainers
import com.containergate.ocr.data.remote.SyncApiService
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

class ShiftExportManager(private val context: Context) {

    fun exportAndShareCsv(
        shift: ShiftSessionEntity,
        transactions: List<TransactionWithContainers>
    ): File {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        val exportDir = File(baseDir, "exports").apply { mkdirs() }
        val fileName = "containergate_${shift.shiftDate}_${shift.shiftType.lowercase()}.csv"
        val csvFile = File(exportDir, fileName)

        val sb = StringBuilder()
        sb.appendLine(
            "Tanggal,Shift,Jam,Arah,Nopol,Urutan_Kontainer,No_Kontainer,Kode_ISO,Valid_ISO,Ukuran,Tipe_Kontainer,Muatan,Petugas,Status_Sync,Waktu_Capture"
        )

        for (txWithItems in transactions) {
            val tx = txWithItems.transaction
            val displayTime = SyncApiService.formatDisplayTime(tx.displayTimeMillis)
            val capturedIso = SyncApiService.formatIso8601(tx.capturedAtMillis)
            val items = txWithItems.sortedContainers

            if (items.isEmpty()) {
                sb.appendLine(
                    listOf(
                        tx.shiftDate,
                        tx.shiftType,
                        displayTime,
                        tx.direction,
                        tx.licensePlate,
                        "",
                        "",
                        "",
                        "",
                        "",
                        "",
                        "",
                        tx.officerName,
                        tx.syncStatus,
                        capturedIso
                    ).joinToString(",") { csvEscape(it) }
                )
            } else {
                for (item in items) {
                    sb.appendLine(
                        listOf(
                            tx.shiftDate,
                            tx.shiftType,
                            displayTime,
                            tx.direction,
                            tx.licensePlate,
                            item.sequenceOrder.toString(),
                            item.containerNumber,
                            item.isoCode.orEmpty(),
                            if (item.isIsoValid) "VALID" else "CEK_MANUAL",
                            item.sizeFeet,
                            item.containerType,
                            item.loadStatus,
                            tx.officerName,
                            tx.syncStatus,
                            capturedIso
                        ).joinToString(",") { csvEscape(it) }
                    )
                }
            }
        }

        // Write UTF-8 with BOM so Excel on Windows opens Indonesian headers cleanly
        FileOutputStream(csvFile).use { fos ->
            fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            fos.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            csvFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Rekap Shift ${shift.shiftDate} (${shift.shiftType})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Bagikan / Simpan CSV Shift").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        return csvFile
    }

    private fun csvEscape(value: String): String {
        return if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }
}
