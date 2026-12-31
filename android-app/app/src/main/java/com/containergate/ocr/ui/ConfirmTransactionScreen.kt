package com.containergate.ocr.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.containergate.ocr.data.local.ContainerSize
import com.containergate.ocr.data.local.ContainerType
import com.containergate.ocr.data.local.DirectionType
import com.containergate.ocr.data.local.LoadStatus
import com.containergate.ocr.data.local.TransactionWithContainers
import com.containergate.ocr.data.remote.SyncApiService
import com.containergate.ocr.data.repository.ContainerDraft
import com.containergate.ocr.data.repository.GateRepository
import com.containergate.ocr.media.PrivatePhotoStorage
import com.containergate.ocr.media.WhatsAppShareHelper
import com.containergate.ocr.ocr.ContainerIsoParser
import com.containergate.ocr.ocr.OcrProcessor
import com.containergate.ocr.ui.theme.GateColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private sealed interface GalleryTarget {
    data object Truck : GalleryTarget
    data class Container(val index: Int) : GalleryTarget
}

data class ConfirmTransactionInput(
    val existingTx: TransactionWithContainers? = null,
    val captureBundle: CaptureBundleResult? = null,
    val initialDirection: String = DirectionType.IN
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConfirmTransactionScreen(
    input: ConfirmTransactionInput,
    repository: GateRepository,
    photoStorage: PrivatePhotoStorage,
    ocrProcessor: OcrProcessor,
    whatsAppShareHelper: WhatsAppShareHelper,
    onCancel: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val existing = input.existingTx
    val capture = input.captureBundle
    val activeShift by repository.observeActiveShift().collectAsState(initial = null)

    var direction by remember {
        mutableStateOf(existing?.transaction?.direction ?: input.initialDirection)
    }
    var displayTimeMillis by remember {
        mutableLongStateOf(existing?.transaction?.displayTimeMillis ?: System.currentTimeMillis())
    }
    var transactionDate by remember {
        mutableStateOf(
            existing?.transaction?.shiftDate
                ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(displayTimeMillis))
        )
    }
    var isDateManuallyEdited by remember { mutableStateOf(existing != null) }
    var licensePlate by remember {
        mutableStateOf(
            (existing?.transaction?.licensePlate
                ?: capture?.plateOcr?.licensePlate
                ?: "").uppercase().replace(Regex("\\s+"), "")
        )
    }
    var rawOcrPlate by remember {
        mutableStateOf(
            existing?.transaction?.rawOcrPlate
                ?: capture?.plateOcr?.licensePlate?.takeIf { it.isNotBlank() }
        )
    }
    var truckPhotoPath by remember {
        mutableStateOf(
            existing?.transaction?.truckPhotoPath
                ?: capture?.truckPhotoPath
                ?: ""
        )
    }
    var pendingGalleryTarget by remember { mutableStateOf<GalleryTarget?>(null) }
    var isScanningGallery by remember { mutableStateOf(false) }
    var zoomPhoto by remember { mutableStateOf<ZoomPhotoRequest?>(null) }

    val containerDrafts = remember {
        mutableStateListOf<ContainerDraft>().apply {
            if (existing != null && existing.sortedContainers.isNotEmpty()) {
                existing.sortedContainers.forEach { c ->
                    add(
                        ContainerDraft(
                            clientItemId = c.clientItemId,
                            containerNumber = c.containerNumber,
                            isoCode = c.isoCode.orEmpty(),
                            sizeFeet = c.sizeFeet,
                            containerType = c.containerType,
                            loadStatus = c.loadStatus,
                            isIsoValid = c.isIsoValid,
                            containerPhotoPath = c.containerPhotoPath,
                            remoteRecordId = c.remoteRecordId,
                            rawOcrContainer = c.rawOcrContainer,
                            rawOcrIso = c.rawOcrIso
                        )
                    )
                }
            } else if (capture != null) {
                add(
                    ContainerDraft(
                        containerNumber = capture.container1Ocr.containerNumber,
                        isoCode = capture.container1Ocr.isoCode.orEmpty(),
                        sizeFeet = capture.container1Ocr.sizeFeet,
                        containerType = capture.container1Ocr.containerType,
                        loadStatus = LoadStatus.FL,
                        isIsoValid = capture.container1Ocr.isIsoValid,
                        containerPhotoPath = capture.container1PhotoPath,
                        rawOcrContainer = capture.container1Ocr.containerNumber.takeIf { it.isNotBlank() },
                        rawOcrIso = capture.container1Ocr.isoCode?.takeIf { it.isNotBlank() }
                    )
                )
                if (capture.container2PhotoPath != null || capture.container2Ocr != null) {
                    val c2 = capture.container2Ocr
                    add(
                        ContainerDraft(
                            containerNumber = c2?.containerNumber.orEmpty(),
                            isoCode = c2?.isoCode.orEmpty(),
                            sizeFeet = c2?.sizeFeet ?: ContainerSize.FT_20,
                            containerType = c2?.containerType ?: ContainerType.DRY,
                            loadStatus = LoadStatus.FL,
                            isIsoValid = c2?.isIsoValid ?: false,
                            containerPhotoPath = capture.container2PhotoPath.orEmpty(),
                            rawOcrContainer = c2?.containerNumber?.takeIf { it.isNotBlank() },
                            rawOcrIso = c2?.isoCode?.takeIf { it.isNotBlank() }
                        )
                    )
                }
            } else {
                add(ContainerDraft())
            }
        }
    }

    var isSaving by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = pendingGalleryTarget
        pendingGalleryTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult

        isScanningGallery = true
        scope.launch {
            val prefix = when (target) {
                GalleryTarget.Truck -> "truck"
                is GalleryTarget.Container -> "ctr${target.index + 1}"
            }
            val file = withContext(Dispatchers.IO) {
                photoStorage.importFromUri(uri, prefix)
            }
            if (file == null) {
                isScanningGallery = false
                Toast.makeText(context, "Gagal mengimpor foto dari galeri.", Toast.LENGTH_SHORT).show()
                return@launch
            }

            when (target) {
                GalleryTarget.Truck -> {
                    truckPhotoPath = file.absolutePath
                    val knownPlates = runCatching { repository.getKnownFleetPlates() }.getOrDefault(emptySet())
                    val ocrRes = runCatching { ocrProcessor.scanLicensePlate(file, knownPlates) }.getOrNull()
                    if (!ocrRes?.licensePlate.isNullOrBlank()) {
                        licensePlate = ocrRes!!.licensePlate
                        rawOcrPlate = ocrRes.licensePlate
                        Toast.makeText(context, "Nopol terbaca: ${ocrRes.licensePlate}", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Foto truk diperbarui dari galeri.", Toast.LENGTH_SHORT).show()
                    }
                }

                is GalleryTarget.Container -> {
                    val idx = target.index
                    if (idx in containerDrafts.indices) {
                        val current = containerDrafts[idx]
                        val learnedPrefixes = runCatching { repository.getLearnedContainerPrefixes() }.getOrDefault(emptySet())
                        val ocrRes = runCatching { ocrProcessor.scanContainer(file, learnedPrefixes) }.getOrNull()
                        containerDrafts[idx] = current.copy(
                            containerPhotoPath = file.absolutePath,
                            containerNumber = ocrRes?.containerNumber?.ifBlank { current.containerNumber }
                                ?: current.containerNumber,
                            isoCode = ocrRes?.isoCode?.ifBlank { current.isoCode } ?: current.isoCode,
                            sizeFeet = if (!ocrRes?.isoCode.isNullOrBlank()) ocrRes!!.sizeFeet else current.sizeFeet,
                            containerType = if (!ocrRes?.isoCode.isNullOrBlank()) ocrRes!!.containerType else current.containerType,
                            isIsoValid = if (!ocrRes?.containerNumber.isNullOrBlank()) {
                                ocrRes!!.isIsoValid
                            } else {
                                current.isIsoValid
                            },
                            rawOcrContainer = ocrRes?.containerNumber?.takeIf { it.isNotBlank() } ?: current.rawOcrContainer,
                            rawOcrIso = ocrRes?.isoCode?.takeIf { it.isNotBlank() } ?: current.rawOcrIso
                        )
                        val msg = if (!ocrRes?.containerNumber.isNullOrBlank()) {
                            "Kontainer ${idx + 1} terbaca: ${ocrRes!!.containerNumber}"
                        } else {
                            "Foto kontainer ${idx + 1} diperbarui dari galeri."
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            isScanningGallery = false
        }
    }

    fun pickFromGallery(target: GalleryTarget) {
        pendingGalleryTarget = target
        galleryLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun saveAndFinish(shareToWa: Boolean) {
        if (licensePlate.isBlank()) {
            Toast.makeText(context, "Nomor polisi wajib diisi.", Toast.LENGTH_SHORT).show()
            return
        }
        if (containerDrafts.isEmpty() || containerDrafts.any { it.containerNumber.isBlank() }) {
            Toast.makeText(context, "Nomor kontainer wajib diisi.", Toast.LENGTH_SHORT).show()
            return
        }
        isSaving = true
        scope.launch {
            val validatedDrafts = containerDrafts.map { draft ->
                val cleanNum = draft.containerNumber.uppercase().replace(Regex("\\s+"), "")
                draft.copy(
                    containerNumber = cleanNum,
                    isIsoValid = ContainerIsoParser.isValidIso6346(cleanNum)
                )
            }
            val saved = repository.saveTransaction(
                existingTxId = existing?.transaction?.id,
                existingClientTxId = existing?.transaction?.clientTxId,
                existingRemoteId = existing?.transaction?.remoteRecordId,
                existingCapturedAtMillis = existing?.transaction?.capturedAtMillis,
                rawOcrPlate = rawOcrPlate,
                licensePlate = licensePlate.uppercase().replace(Regex("\\s+"), ""),
                direction = direction,
                displayTimeMillis = displayTimeMillis,
                explicitShiftDate = transactionDate,
                isSharedToWa = shareToWa || (existing?.transaction?.isSharedToWa == true),
                truckPhotoPath = truckPhotoPath,
                containers = validatedDrafts
            )
            if (shareToWa) {
                whatsAppShareHelper.shareTransaction(saved)
            } else {
                Toast.makeText(context, "Transaksi tersimpan & masuk antrean sinkronisasi.", Toast.LENGTH_SHORT).show()
            }
            isSaving = false
            onSaved()
        }
    }

    Scaffold(
        containerColor = GateColors.PaperBg,
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (existing != null) "Edit Transaksi Gerbang" else "Konfirmasi & Edit Scan",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    if (existing != null) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            enabled = !isSaving && !isDeleting
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Hapus transaksi",
                                tint = Color(0xFFFCA5A5)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = GateColors.HarborNavy,
                    titleContentColor = Color.White
                )
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GateColors.CardSurface)
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            ) {
                HorizontalDivider(color = GateColors.BorderSlate)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { saveAndFinish(shareToWa = false) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Simpan Saja", fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = { saveAndFinish(shareToWa = true) },
                        enabled = !isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(50.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Simpan & Kirim WA", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Direction + Time Card
            if (isScanningGallery) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = GateColors.CargoOrange
                    )
                    Text(
                        text = "Mengimpor & membaca OCR dari foto galeri...",
                        fontSize = 12.sp,
                        color = GateColors.InkSecondary
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = GateColors.CardSurface),
                border = BorderStroke(1.dp, GateColors.BorderSlate),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { direction = DirectionType.IN },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (direction == DirectionType.IN) GateColors.EmeraldText else GateColors.PaperBg,
                                contentColor = if (direction == DirectionType.IN) Color.White else GateColors.InkPrimary
                            )
                        ) {
                            Text("MASUK (IN)", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { direction = DirectionType.OUT },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (direction == DirectionType.OUT) GateColors.CobaltText else GateColors.PaperBg,
                                contentColor = if (direction == DirectionType.OUT) Color.White else GateColors.InkPrimary
                            )
                        ) {
                            Text("KELUAR (OUT)", fontWeight = FontWeight.Bold)
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column {
                            Text("Tanggal & Jam Transaksi", fontSize = 12.sp, color = GateColors.InkSecondary)
                            Text(
                                text = "$transactionDate  |  ${SyncApiService.formatDisplayTime(displayTimeMillis)}",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = GateColors.InkPrimary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val parts = transactionDate.split("-")
                                    val cal = Calendar.getInstance().apply {
                                        if (parts.size == 3) {
                                            val y = parts[0].toIntOrNull()
                                            val m = parts[1].toIntOrNull()
                                            val d = parts[2].toIntOrNull()
                                            if (y != null && m != null && d != null) {
                                                set(Calendar.YEAR, y)
                                                set(Calendar.MONTH, m - 1)
                                                set(Calendar.DAY_OF_MONTH, d)
                                            }
                                        }
                                    }
                                    DatePickerDialog(
                                        context,
                                        { _, year, monthZeroBased, dayOfMonth ->
                                            val pickedDate = String.format(
                                                Locale.US,
                                                "%04d-%02d-%02d",
                                                year,
                                                monthZeroBased + 1,
                                                dayOfMonth
                                            )
                                            transactionDate = pickedDate
                                            isDateManuallyEdited = true
                                            displayTimeMillis = SyncApiService.parseDisplayTimeMillis(
                                                shiftDate = pickedDate,
                                                displayTime = SyncApiService.formatDisplayTime(displayTimeMillis),
                                                fallbackMillis = displayTimeMillis
                                            )
                                        },
                                        cal.get(Calendar.YEAR),
                                        cal.get(Calendar.MONTH),
                                        cal.get(Calendar.DAY_OF_MONTH)
                                    ).show()
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ubah Tanggal", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    val cal = Calendar.getInstance().apply { timeInMillis = displayTimeMillis }
                                    TimePickerDialog(
                                        context,
                                        { _, hour, minute ->
                                            val updated = Calendar.getInstance().apply {
                                                timeInMillis = displayTimeMillis
                                                set(Calendar.HOUR_OF_DAY, hour)
                                                set(Calendar.MINUTE, minute)
                                            }
                                            val nextMillis = updated.timeInMillis
                                            if (!isDateManuallyEdited) {
                                                val shift = activeShift
                                                if (shift != null) {
                                                    transactionDate = GateRepository.resolveTransactionDate(
                                                        shiftDate = shift.shiftDate,
                                                        shiftType = shift.shiftType,
                                                        capturedAtMillis = existing?.transaction?.capturedAtMillis ?: System.currentTimeMillis(),
                                                        displayTimeMillis = nextMillis
                                                    )
                                                }
                                            }
                                            displayTimeMillis = SyncApiService.parseDisplayTimeMillis(
                                                shiftDate = transactionDate,
                                                displayTime = String.format(Locale.US, "%02d:%02d", hour, minute),
                                                fallbackMillis = nextMillis
                                            )
                                        },
                                        cal.get(Calendar.HOUR_OF_DAY),
                                        cal.get(Calendar.MINUTE),
                                        true
                                    ).show()
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ubah Jam", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Truck / License Plate Card
            Card(
                colors = CardDefaults.cardColors(containerColor = GateColors.CardSurface),
                border = BorderStroke(1.dp, GateColors.BorderSlate),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Foto Truk & Nomor Polisi",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = GateColors.InkPrimary
                        )
                        OutlinedButton(
                            onClick = { pickFromGallery(GalleryTarget.Truck) },
                            enabled = !isScanningGallery,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (truckPhotoPath.isNotBlank()) "Ganti Galeri" else "Upload Galeri",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasDisplayablePhoto(truckPhotoPath)) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(GateColors.PaperBg)
                                    .clickable {
                                        zoomPhoto = ZoomPhotoRequest(
                                            title = if (licensePlate.isNotBlank()) "Foto Truk ($licensePlate)" else "Foto Truk",
                                            filePath = truckPhotoPath
                                        )
                                    }
                            ) {
                                AsyncImage(
                                    model = toCoilPhotoModel(truckPhotoPath),
                                    contentDescription = "Lihat dan perbesar foto truk",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                                        .padding(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ZoomIn,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = licensePlate,
                            onValueChange = { licensePlate = it.uppercase().replace(Regex("\\s+"), "") },
                            label = { Text("Nomor Polisi (Nopol)") },
                            placeholder = { Text("B9216UIZ") },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Container Cards (1 or 2)
            containerDrafts.forEachIndexed { index, draft ->
                val isValidIso = ContainerIsoParser.isValidIso6346(draft.containerNumber)
                Card(
                    colors = CardDefaults.cardColors(containerColor = GateColors.CardSurface),
                    border = BorderStroke(1.dp, GateColors.BorderSlate),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Kontainer ${index + 1}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = GateColors.InkPrimary
                                )
                                Box(
                                    modifier = Modifier
                                        .background(
                                            if (isValidIso) GateColors.EmeraldBg else GateColors.AmberBg,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = if (isValidIso) "ISO 6346 Valid" else "Perlu Cek Manual",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isValidIso) GateColors.EmeraldText else GateColors.AmberText
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { pickFromGallery(GalleryTarget.Container(index)) },
                                    enabled = !isScanningGallery,
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (draft.containerPhotoPath.isNotBlank()) "Ganti" else "Galeri",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (containerDrafts.size > 1) {
                                    IconButton(
                                        onClick = { containerDrafts.removeAt(index) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Hapus kontainer ${index + 1}",
                                            tint = GateColors.DangerText
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hasDisplayablePhoto(draft.containerPhotoPath)) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(GateColors.PaperBg)
                                        .clickable {
                                            val label = if (draft.containerNumber.isNotBlank()) {
                                                "Kontainer ${index + 1} (${draft.containerNumber})"
                                            } else {
                                                "Foto Kontainer ${index + 1}"
                                            }
                                            zoomPhoto = ZoomPhotoRequest(
                                                title = label,
                                                filePath = draft.containerPhotoPath
                                            )
                                        }
                                ) {
                                    AsyncImage(
                                        model = toCoilPhotoModel(draft.containerPhotoPath),
                                        contentDescription = "Lihat dan perbesar foto kontainer ${index + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(3.dp)
                                            .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(5.dp))
                                            .padding(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ZoomIn,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = draft.containerNumber,
                                onValueChange = { raw ->
                                    val upper = raw.uppercase().replace(Regex("\\s+"), "")
                                    containerDrafts[index] = draft.copy(
                                        containerNumber = upper,
                                        isIsoValid = ContainerIsoParser.isValidIso6346(upper)
                                    )
                                },
                                label = { Text("Nomor Kontainer (11 karakter)") },
                                placeholder = { Text("EGSU1285244") },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = draft.isoCode,
                                onValueChange = { raw ->
                                    val upper = raw.uppercase().take(4)
                                    val inferredSize = if (upper.isNotEmpty()) {
                                        ContainerIsoParser.inferSizeFromIsoCode(upper)
                                    } else {
                                        draft.sizeFeet
                                    }
                                    val inferredType = if (upper.length >= 3) {
                                        ContainerIsoParser.inferTypeFromIsoCode(upper)
                                    } else {
                                        draft.containerType
                                    }
                                    containerDrafts[index] = draft.copy(
                                        isoCode = upper,
                                        sizeFeet = inferredSize,
                                        containerType = inferredType
                                    )
                                },
                                label = { Text("Kode ISO") },
                                placeholder = { Text("45G1") },
                                singleLine = true,
                                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                modifier = Modifier.weight(1f)
                            )

                            ToggleSegment(
                                options = listOf(ContainerSize.FT_20, ContainerSize.FT_40),
                                selected = draft.sizeFeet,
                                onSelect = { containerDrafts[index] = draft.copy(sizeFeet = it) },
                                modifier = Modifier.weight(1f)
                            )

                            ToggleSegment(
                                options = listOf(LoadStatus.FL, LoadStatus.MT),
                                selected = draft.loadStatus,
                                onSelect = { containerDrafts[index] = draft.copy(loadStatus = it) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Tipe Kontainer (otomatis dari Kode ISO)",
                                fontSize = 11.sp,
                                color = GateColors.InkSecondary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ContainerType.ALL.forEach { typeOption ->
                                    FilterChip(
                                        selected = draft.containerType == typeOption,
                                        onClick = {
                                            containerDrafts[index] = draft.copy(containerType = typeOption)
                                        },
                                        label = {
                                            Text(
                                                text = typeOption,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (containerDrafts.size < 2) {
                OutlinedButton(
                    onClick = { containerDrafts.add(ContainerDraft(sizeFeet = ContainerSize.FT_20)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Tambah Kontainer ke-2 (Combo)", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    zoomPhoto?.let { req ->
        PhotoZoomDialog(
            photo = req,
            onDismiss = { zoomPhoto = null }
        )
    }

    if (showDeleteConfirm && existing != null) {
        AlertDialog(
            onDismissRequest = { if (!isDeleting) showDeleteConfirm = false },
            title = { Text("Hapus Transaksi?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Transaksi ${existing.transaction.licensePlate} beserta fotonya akan dihapus dari perangkat ini dan dari server (jika tersinkron & online).",
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeleting = true
                        scope.launch {
                            val remoteOk = repository.deleteTransaction(existing.transaction.id)
                            isDeleting = false
                            showDeleteConfirm = false
                            Toast.makeText(
                                context,
                                if (remoteOk) {
                                    "Transaksi berhasil dihapus."
                                } else {
                                    "Dihapus di HP. Hapus di server gagal (offline)."
                                },
                                Toast.LENGTH_LONG
                            ).show()
                            onSaved()
                        }
                    },
                    enabled = !isDeleting,
                    colors = ButtonDefaults.buttonColors(containerColor = GateColors.DangerText)
                ) {
                    Text(if (isDeleting) "Menghapus..." else "Hapus", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    enabled = !isDeleting
                ) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun ToggleSegment(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { opt ->
            val isSelected = selected == opt
            Button(
                onClick = { onSelect(opt) },
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
                shape = RoundedCornerShape(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSelected) GateColors.HarborNavy else GateColors.PaperBg,
                    contentColor = if (isSelected) Color.White else GateColors.InkPrimary
                )
            ) {
                Text(opt, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}
