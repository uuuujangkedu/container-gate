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

    fun shareTransaction(txWithContainers: TransactionWithContainers) {
        val caption = buildCaption(txWithContainers)
        copyToClipboard(caption)

        val uris = ArrayList<Uri>()
        val truckFile = File(txWithContainers.transaction.truckPhotoPath)
        if (truckFile.exists()) {
            uris.add(photoStorage.getUriForFile(truckFile))
        }
        for (item in txWithContainers.sortedContainers) {
            val containerFile = File(item.containerPhotoPath)
            if (containerFile.exists()) {
                uris.add(photoStorage.getUriForFile(containerFile))
            }
        }

        val intent = if (uris.isEmpty()) {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, caption)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/jpeg"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        Toast.makeText(
            context,
            "Caption sudah disalin ke clipboard. Tempel di WhatsApp jika diperlukan.",
            Toast.LENGTH_LONG
        ).show()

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
}
