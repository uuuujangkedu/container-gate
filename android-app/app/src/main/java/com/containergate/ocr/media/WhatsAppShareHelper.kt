package com.containergate.ocr.media

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.containergate.ocr.data.local.TransactionWithContainers
import com.containergate.ocr.data.remote.SyncApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class WhatsAppShareHelper(
    private val context: Context,
    private val photoStorage: PrivatePhotoStorage
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun buildCaption(txWithContainers: TransactionWithContainers): String =
        formatCaption(txWithContainers)

    fun buildBatchCaption(transactions: List<TransactionWithContainers>): String =
        formatBatchCaption(transactions)

    suspend fun shareTransaction(txWithContainers: TransactionWithContainers) {
        shareBatchTransactions(listOf(txWithContainers))
    }

    suspend fun shareBatchTransactions(transactions: List<TransactionWithContainers>) {
        if (transactions.isEmpty()) return
        val ordered = transactions.sortedBy { it.transaction.displayTimeMillis }
        val caption = buildBatchCaption(ordered)

        val allUris = withContext(Dispatchers.IO) {
            resolvePhotoUris(ordered)
        }

        withContext(Dispatchers.Main) {
            copyToClipboard(caption)

            val truncatedPhotos = allUris.size > MAX_WHATSAPP_PHOTOS
            val urisToSend = if (truncatedPhotos) {
                ArrayList(allUris.take(MAX_WHATSAPP_PHOTOS))
            } else {
                ArrayList(allUris)
            }

            val intent = when {
                urisToSend.isEmpty() -> {
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, caption)
                    }
                }
                urisToSend.size == 1 -> {
                    val singleUri = urisToSend.first()
                    Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, singleUri)
                        putExtra(Intent.EXTRA_TEXT, caption)
                        clipData = ClipData.newRawUri("Foto Gerbang", singleUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                else -> {
                    val clip = ClipData.newRawUri("Foto Gerbang", urisToSend.first())
                    for (i in 1 until urisToSend.size) {
                        clip.addItem(ClipData.Item(urisToSend[i]))
                    }
                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "image/jpeg"
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, urisToSend)
                        putExtra(Intent.EXTRA_TEXT, caption)
                        clipData = clip
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
            }

            val toastMsg = when {
                truncatedPhotos -> "Caption disalin ke clipboard (maks $MAX_WHATSAPP_PHOTOS foto per kirim WA)."
                urisToSend.isEmpty() -> "Tidak ada foto tersimpan. Teks disalin ke clipboard."
                else -> "Foto (${urisToSend.size}) & teks siap dikirim ke WhatsApp."
            }
            Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()

            val launchIntent = resolveWhatsAppTargetIntent(intent)
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
        }
    }

    private fun resolveWhatsAppTargetIntent(baseIntent: Intent): Intent {
        val packages = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in packages) {
            val candidate = Intent(baseIntent).apply { setPackage(pkg) }
            if (context.packageManager.resolveActivity(candidate, 0) != null) {
                return candidate
            }
        }
        return Intent.createChooser(baseIntent, "Kirim laporan gerbang via")
    }

    private fun resolvePhotoUris(ordered: List<TransactionWithContainers>): List<Uri> {
        val uris = mutableListOf<Uri>()
        val seenKeys = mutableSetOf<String>()

        fun addPhotoPath(rawPath: String) {
            val path = rawPath.trim()
            if (path.isBlank() || !seenKeys.add(path)) return

            if (!SyncApiService.isRemotePhotoUrl(path)) {
                val localFile = File(path)
                if (localFile.exists() && localFile.length() > 0L) {
                    uris.add(photoStorage.getUriForFile(localFile))
                }
                return
            }

            val cached = downloadRemotePhotoToCache(path)
            if (cached != null && cached.exists() && cached.length() > 0L) {
                uris.add(photoStorage.getUriForFile(cached))
            }
        }

        for (txWithContainers in ordered) {
            addPhotoPath(txWithContainers.transaction.truckPhotoPath)
            for (item in txWithContainers.sortedContainers) {
                addPhotoPath(item.containerPhotoPath)
            }
        }
        return uris
    }

    private fun downloadRemotePhotoToCache(url: String): File? {
        val cacheDir = File(context.cacheDir, "wa_share_cache").apply {
            if (!exists()) mkdirs()
        }
        val hash = abs(url.hashCode().toLong())
        val outFile = File(cacheDir, "wa_${hash}.jpg")
        if (outFile.exists() && outFile.length() > 0L) {
            return outFile
        }
        return try {
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val body = res.body ?: return null
                val tmpFile = File(cacheDir, "wa_${hash}.tmp")
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }
                if (tmpFile.exists() && tmpFile.length() > 0L) {
                    if (outFile.exists()) outFile.delete()
                    tmpFile.renameTo(outFile)
                    outFile
                } else {
                    tmpFile.delete()
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ContainerGate Laporan", text))
    }

    companion object {
        private const val MAX_WHATSAPP_PHOTOS = 30

        fun formatCaption(txWithContainers: TransactionWithContainers): String {
            val tx = txWithContainers.transaction
            val lines = mutableListOf<String>()
            lines.add(tx.direction.trim().uppercase())
            lines.add(tx.licensePlate.trim().uppercase())
            txWithContainers.sortedContainers.forEach { item ->
                val containerLine = listOf(
                    item.containerNumber.trim().uppercase(),
                    item.loadStatus.trim().uppercase(),
                    item.sizeFeet.trim()
                ).filter { it.isNotBlank() }.joinToString(" ")
                if (containerLine.isNotBlank()) {
                    lines.add(containerLine)
                }
            }
            return lines.joinToString("\n")
        }

        fun formatBatchCaption(transactions: List<TransactionWithContainers>): String {
            if (transactions.size == 1) return formatCaption(transactions.first())
            return transactions
                .sortedBy { it.transaction.displayTimeMillis }
                .joinToString("\n\n") { formatCaption(it) }
        }
    }
}
