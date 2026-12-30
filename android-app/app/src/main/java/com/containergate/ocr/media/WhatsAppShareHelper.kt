package com.containergate.ocr.media

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.containergate.ocr.data.local.TransactionWithContainers
import com.containergate.ocr.data.remote.SyncApiService
import java.io.File

class WhatsAppShareHelper(
    private val context: Context,
    private val photoStorage: PrivatePhotoStorage
) {

    fun buildCaption(txWithContainers: TransactionWithContainers): String {
        val tx = txWithContainers.transaction
        val time = SyncApiService.formatDisplayTime(tx.displayTimeMillis)
        val sb = StringBuilder()
        sb.appendLine("*LAPORAN GERBANG ${tx.direction}*")
        sb.appendLine("Jam: $time (${tx.shiftDate} / ${tx.shiftType})")
        sb.appendLine("Nopol: *${tx.licensePlate}*")

        txWithContainers.sortedContainers.forEachIndexed { idx, item ->
            val isoPart = item.isoCode?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
            val checkMark = if (item.isIsoValid) "Valid" else "Cek Manual"
            sb.appendLine(
                "Kontainer ${idx + 1}: *${item.containerNumber}* ($checkMark) | ${item.sizeFeet} ${item.containerType}$isoPart | ${item.loadStatus}"
            )
        }
        sb.append("Petugas: ${tx.officerName}")
        return sb.toString()
    }

    fun buildBatchCaption(transactions: List<TransactionWithContainers>): String {
        if (transactions.size == 1) return buildCaption(transactions.first())
        val ordered = transactions.sortedBy { it.transaction.displayTimeMillis }
        val firstTx = ordered.first().transaction
        val sb = StringBuilder()
        sb.appendLine("*LAPORAN GERBANG (${ordered.size} TRUK)*")
        sb.appendLine("Shift: ${firstTx.shiftDate} / ${firstTx.shiftType}")
        sb.appendLine()

        ordered.forEachIndexed { txIdx, txWithContainers ->
            val tx = txWithContainers.transaction
            val time = SyncApiService.formatDisplayTime(tx.displayTimeMillis)
            sb.appendLine("${txIdx + 1}. [$time] *${tx.direction}* | *${tx.licensePlate}*")
            txWithContainers.sortedContainers.forEach { item ->
                val isoPart = item.isoCode?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                val checkMark = if (item.isIsoValid) "Valid" else "Cek Manual"
                sb.appendLine(
                    "   - *${item.containerNumber}* ($checkMark) | ${item.sizeFeet} ${item.containerType}$isoPart | ${item.loadStatus}"
                )
            }
        }

        val officers = ordered.map { it.transaction.officerName }.distinct().joinToString(", ")
        sb.appendLine()
        sb.append("Petugas: $officers")
        return sb.toString()
    }

    fun shareTransaction(txWithContainers: TransactionWithContainers) {
        shareBatchTransactions(listOf(txWithContainers))
    }

    fun shareBatchTransactions(transactions: List<TransactionWithContainers>) {
        if (transactions.isEmpty()) return
        val ordered = transactions.sortedBy { it.transaction.displayTimeMillis }
        val caption = buildBatchCaption(ordered)
        copyToClipboard(caption)

        val allUris = ArrayList<Uri>()
        for (txWithContainers in ordered) {
            val truckFile = File(txWithContainers.transaction.truckPhotoPath)
            if (truckFile.exists()) {
                allUris.add(photoStorage.getUriForFile(truckFile))
            }
            for (item in txWithContainers.sortedContainers) {
                val containerFile = File(item.containerPhotoPath)
                if (containerFile.exists()) {
                    allUris.add(photoStorage.getUriForFile(containerFile))
                }
            }
        }

        val truncatedPhotos = allUris.size > MAX_WHATSAPP_PHOTOS
        val urisToSend = if (truncatedPhotos) {
            ArrayList(allUris.take(MAX_WHATSAPP_PHOTOS))
        } else {
            allUris
        }

        val intent = if (urisToSend.isEmpty()) {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, caption)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/jpeg"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, urisToSend)
                putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val toastMsg = if (truncatedPhotos) {
            "Caption ${ordered.size} truk disalin ke clipboard (maks $MAX_WHATSAPP_PHOTOS foto per kirim WA)."
        } else {
            "Caption ${ordered.size} truk disalin ke clipboard. Tempel di grup WhatsApp jika diperlukan."
        }
        Toast.makeText(context, toastMsg, Toast.LENGTH_LONG).show()

        val waIntent = Intent(intent).apply { setPackage("com.whatsapp") }
        val resolvedWa = context.packageManager.resolveActivity(waIntent, 0)
        val launchIntent = if (resolvedWa != null) {
            waIntent
        } else {
            Intent.createChooser(intent, "Kirim laporan gerbang via")
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
    }

    private fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ContainerGate Laporan", text))
    }

    companion object {
        private const val MAX_WHATSAPP_PHOTOS = 30
    }
}
