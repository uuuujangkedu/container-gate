package com.containergate.ocr.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.containergate.ocr.data.DuplicateDetector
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
import kotlinx.coroutines.flow.flowOf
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

private data class ConfirmPhotoSnapshot(
    val truckPhotoPath: String,
    val licensePlate: String,
    val rawOcrPlate: String?,
    val containerDrafts: List<ContainerDraft>,
    val actionLabel: String
)

private data class ContainerOcrSuggestion(
    val containerNumber: String,
    val isoCode: String,
    val sizeFeet: String,
    val containerType: String,
    val isIsoValid: Boolean
)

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
    val shiftTransactionsFlow = remember(activeShift?.id) {
        activeShift?.let { repository.observeTransactionsForShift(it.id) } ?: flowOf(emptyList())
    }
    val shiftTransactions by shiftTransactionsFlow.collectAsState(initial = emptyList())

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
    val undoHistory = remember { mutableStateListOf<ConfirmPhotoSnapshot>() }
    var pendingPlateSuggestion by remember { mutableStateOf<String?>(null) }
    val pendingContainerSuggestions = remember { mutableStateMapOf<Int, ContainerOcrSuggestion>() }
    var pendingDuplicateConfirmShareWa by remember { mutableStateOf<Boolean?>(null) }

    val duplicateMatches = remember(
        shiftTransactions,
        existing?.transaction?.id,
        direction,
        licensePlate,
        containerDrafts.map { it.containerNumber }
    ) {
        DuplicateDetector.findMatchesForInput(
            existingTransactions = shiftTransactions,
            excludeTxId = existing?.transaction?.id,
            direction = direction,
            licensePlate = licensePlate,
            containerNumbers = containerDrafts.map { it.containerNumber }
        )
    }
    val strongDuplicateMatches = remember(duplicateMatches) {
        duplicateMatches.filter { it.isStrongContainerDuplicate }
    }

    fun pushUndoSnapshot(actionLabel: String) {
        undoHistory.add(
            ConfirmPhotoSnapshot(
                truckPhotoPath = truckPhotoPath,
                licensePlate = licensePlate,
                rawOcrPlate = rawOcrPlate,
                containerDrafts = containerDrafts.map { it.copy() },
                actionLabel = actionLabel
            )
        )
        if (undoHistory.size > 15) {
            undoHistory.removeAt(0)
        }
    }

    fun performUndo() {
        if (undoHistory.isEmpty() || isScanningGallery) return
        val snap = undoHistory.removeAt(undoHistory.lastIndex)
        truckPhotoPath = snap.truckPhotoPath
        licensePlate = snap.licensePlate
        rawOcrPlate = snap.rawOcrPlate
        containerDrafts.clear()
        containerDrafts.addAll(snap.containerDrafts.map { it.copy() })
        pendingPlateSuggestion = null
        pendingContainerSuggestions.clear()
        Toast.makeText(context, "Dibatalkan: ${snap.actionLabel}", Toast.LENGTH_SHORT).show()
    }

    suspend fun resolvePhotoFileForOcr(path: String): File? {
        if (path.isBlank()) return null
        if (!SyncApiService.isRemotePhotoUrl(path)) {
            val local = File(path)
            return if (local.exists()) local else null
        }
        val tmp = File(context.cacheDir, "ocr_remote_${path.hashCode().toUInt()}.jpg")
        if (tmp.exists() && tmp.length() > 0L) return tmp
        val ok = repository.downloadPhotoForOcr(path, tmp)
        return if (ok) tmp else null
    }

    fun applySmartTruckOcr(detectedPlate: String?, isExplicitRescan: Boolean) {
        val clean = detectedPlate?.uppercase()?.replace(Regex("\\s+"), "").orEmpty()
        if (clean.isBlank()) {
            if (isExplicitRescan) {
                Toast.makeText(context, "OCR belum berhasil membaca nopol dari foto ini.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Foto truk diperbarui dari galeri.", Toast.LENGTH_SHORT).show()
            }
            return
        }
        rawOcrPlate = clean
        val isEditingExistingWithText = existing != null && licensePlate.isNotBlank() && licensePlate != clean
        if (isEditingExistingWithText) {
            pendingPlateSuggestion = clean
            Toast.makeText(context, "Saran OCR nopol tersedia: $clean (ketuk Pakai).", Toast.LENGTH_SHORT).show()
        } else {
            if (isExplicitRescan && licensePlate != clean) {
                pushUndoSnapshot("Baca Ulang Nopol")
            }
            licensePlate = clean
            pendingPlateSuggestion = null
            Toast.makeText(context, "Nopol terbaca: $clean", Toast.LENGTH_SHORT).show()
        }
    }

    fun applySmartContainerOcr(
        idx: Int,
        ocrNum: String?,
        ocrIso: String?,
        ocrSize: String,
        ocrType: String,
        ocrValid: Boolean,
        isExplicitRescan: Boolean
    ) {
        if (idx !in containerDrafts.indices) return
        val current = containerDrafts[idx]
        val cleanNum = ocrNum?.uppercase()?.replace(Regex("\\s+"), "").orEmpty()
        val cleanIso = ocrIso?.uppercase()?.replace(Regex("\\s+"), "").orEmpty()
        if (cleanNum.isBlank() && cleanIso.isBlank()) {
            if (isExplicitRescan) {
                Toast.makeText(context, "OCR belum berhasil membaca kontainer ${idx + 1}.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Foto kontainer ${idx + 1} diperbarui dari galeri.", Toast.LENGTH_SHORT).show()
            }
            return
        }

        val nextNum = cleanNum.ifBlank { current.containerNumber }
        val nextIso = cleanIso.ifBlank { current.isoCode }
        val nextSize = if (cleanIso.isNotBlank()) ocrSize else current.sizeFeet
        val nextType = if (cleanIso.isNotBlank()) ocrType else current.containerType
        val nextValid = if (cleanNum.isNotBlank()) ocrValid else current.isIsoValid

        val differsFromExisting = existing != null &&
            current.containerNumber.isNotBlank() &&
            (nextNum != current.containerNumber || (cleanIso.isNotBlank() && nextIso != current.isoCode))

        if (differsFromExisting) {
            pendingContainerSuggestions[idx] = ContainerOcrSuggestion(
                containerNumber = nextNum,
                isoCode = nextIso,
                sizeFeet = nextSize,
                containerType = nextType,
                isIsoValid = nextValid
            )
            Toast.makeText(context, "Saran OCR Kontainer ${idx + 1}: $nextNum (ketuk Pakai).", Toast.LENGTH_SHORT).show()
        } else {
            if (isExplicitRescan && (nextNum != current.containerNumber || nextIso != current.isoCode)) {
                pushUndoSnapshot("Baca Ulang Kontainer ${idx + 1}")
            }
            containerDrafts[idx] = current.copy(
                containerNumber = nextNum,
                isoCode = nextIso,
                sizeFeet = nextSize,
                containerType = nextType,
                isIsoValid = nextValid,
                rawOcrContainer = cleanNum.takeIf { it.isNotBlank() } ?: current.rawOcrContainer,
                rawOcrIso = cleanIso.takeIf { it.isNotBlank() } ?: current.rawOcrIso
            )
            pendingContainerSuggestions.remove(idx)
            val msg = if (cleanNum.isNotBlank()) {
                "Kontainer ${idx + 1} terbaca: $cleanNum"
            } else {
                "ISO Kontainer ${idx + 1} terbaca: $cleanIso"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun rescanTruckPhoto() {
        if (isScanningGallery || truckPhotoPath.isBlank()) return
        isScanningGallery = true
        scope.launch {
            val file = resolvePhotoFileForOcr(truckPhotoPath)
            if (file == null) {
                isScanningGallery = false
                Toast.makeText(context, "Foto truk tidak dapat dimuat untuk OCR.", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val knownPlates = runCatching { repository.getKnownFleetPlates() }.getOrDefault(emptySet())
            val ocrRes = runCatching { ocrProcessor.scanLicensePlate(file, knownPlates) }.getOrNull()
            isScanningGallery = false
            applySmartTruckOcr(ocrRes?.licensePlate, isExplicitRescan = true)
        }
    }

    fun rescanContainerPhoto(idx: Int) {
        if (isScanningGallery || idx !in containerDrafts.indices) return
        val path = containerDrafts[idx].containerPhotoPath
        if (path.isBlank()) return
        isScanningGallery = true
        scope.launch {
            val file = resolvePhotoFileForOcr(path)
            if (file == null) {
                isScanningGallery = false
                Toast.makeText(context, "Foto kontainer ${idx + 1} tidak dapat dimuat untuk OCR.", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val learnedPrefixes = runCatching { repository.getLearnedContainerPrefixes() }.getOrDefault(emptySet())
            val ocrRes = runCatching { ocrProcessor.scanContainer(file, learnedPrefixes) }.getOrNull()
            isScanningGallery = false
            applySmartContainerOcr(
                idx = idx,
                ocrNum = ocrRes?.containerNumber,
                ocrIso = ocrRes?.isoCode,
                ocrSize = ocrRes?.sizeFeet ?: containerDrafts[idx].sizeFeet,
                ocrType = ocrRes?.containerType ?: containerDrafts[idx].containerType,
                ocrValid = ocrRes?.isIsoValid ?: false,
                isExplicitRescan = true
            )
        }
    }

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
                    pushUndoSnapshot("Ganti Foto Truk")
                    truckPhotoPath = file.absolutePath
                    val knownPlates = runCatching { repository.getKnownFleetPlates() }.getOrDefault(emptySet())
                    val ocrRes = runCatching { ocrProcessor.scanLicensePlate(file, knownPlates) }.getOrNull()
                    applySmartTruckOcr(ocrRes?.licensePlate, isExplicitRescan = false)
                }

                is GalleryTarget.Container -> {
                    val idx = target.index
                    if (idx in containerDrafts.indices) {
                        pushUndoSnapshot("Ganti Foto Kontainer ${idx + 1}")
                        containerDrafts[idx] = containerDrafts[idx].copy(containerPhotoPath = file.absolutePath)
                        val learnedPrefixes = runCatching { repository.getLearnedContainerPrefixes() }.getOrDefault(emptySet())
                        val ocrRes = runCatching { ocrProcessor.scanContainer(file, learnedPrefixes) }.getOrNull()
                        applySmartContainerOcr(
                            idx = idx,
                            ocrNum = ocrRes?.containerNumber,
                            ocrIso = ocrRes?.isoCode,
                            ocrSize = ocrRes?.sizeFeet ?: containerDrafts[idx].sizeFeet,
                            ocrType = ocrRes?.containerType ?: containerDrafts[idx].containerType,
                            ocrValid = ocrRes?.isIsoValid ?: false,
                            isExplicitRescan = false
                        )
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

    fun slotLabel(slotIdx: Int): String = when (slotIdx) {
        0 -> "Truk"
        1 -> "Kontainer 1"
        else -> "Kontainer $slotIdx"
    }

    fun getSlotPhotoPath(slotIdx: Int): String = when (slotIdx) {
        0 -> truckPhotoPath
        else -> containerDrafts.getOrNull(slotIdx - 1)?.containerPhotoPath.orEmpty()
    }

    fun setSlotPhotoPath(slotIdx: Int, path: String) {
        if (slotIdx == 0) {
            truckPhotoPath = path
        } else {
            val cIdx = slotIdx - 1
            if (cIdx in containerDrafts.indices) {
                containerDrafts[cIdx] = containerDrafts[cIdx].copy(containerPhotoPath = path)
            }
        }
    }

    fun swapPhotoSlots(fromIdx: Int, toIdx: Int) {
        if (fromIdx == toIdx || isScanningGallery) return
        val maxSlot = containerDrafts.size
        if (fromIdx !in 0..maxSlot || toIdx !in 0..maxSlot) return

        val pathFrom = getSlotPhotoPath(fromIdx)
        val pathTo = getSlotPhotoPath(toIdx)
        if (pathFrom.isBlank() && pathTo.isBlank()) return

        pushUndoSnapshot("Tukar ${slotLabel(fromIdx)} & ${slotLabel(toIdx)}")
        setSlotPhotoPath(fromIdx, pathTo)
        setSlotPhotoPath(toIdx, pathFrom)

        isScanningGallery = true
        scope.launch {
            val touchedSlots = setOf(fromIdx, toIdx)
            val knownPlates = if (0 in touchedSlots) {
                runCatching { repository.getKnownFleetPlates() }.getOrDefault(emptySet())
            } else {
                emptySet()
            }
            val learnedPrefixes = if (touchedSlots.any { it > 0 }) {
                runCatching { repository.getLearnedContainerPrefixes() }.getOrDefault(emptySet())
            } else {
                emptySet()
            }

            if (0 in touchedSlots) {
                val f = resolvePhotoFileForOcr(truckPhotoPath)
                if (f != null) {
                    val ocrRes = runCatching { ocrProcessor.scanLicensePlate(f, knownPlates) }.getOrNull()
                    if (!ocrRes?.licensePlate.isNullOrBlank()) {
                        val clean = ocrRes!!.licensePlate
                        rawOcrPlate = clean
                        if (existing != null && licensePlate.isNotBlank() && licensePlate != clean) {
                            pendingPlateSuggestion = clean
                        } else {
                            licensePlate = clean
                            pendingPlateSuggestion = null
                        }
                    }
                }
            }

            for (slotIdx in touchedSlots) {
                if (slotIdx <= 0) continue
                val cIdx = slotIdx - 1
                if (cIdx !in containerDrafts.indices) continue
                val current = containerDrafts[cIdx]
                val f = resolvePhotoFileForOcr(current.containerPhotoPath)
                if (f != null) {
                    val ocrRes = runCatching { ocrProcessor.scanContainer(f, learnedPrefixes) }.getOrNull()
                    if (ocrRes != null && (ocrRes.containerNumber.isNotBlank() || !ocrRes.isoCode.isNullOrBlank())) {
                        val nextNum = ocrRes.containerNumber.ifBlank { current.containerNumber }
                        val nextIso = ocrRes.isoCode?.ifBlank { current.isoCode } ?: current.isoCode
                        val nextSize = if (!ocrRes.isoCode.isNullOrBlank()) ocrRes.sizeFeet else current.sizeFeet
                        val nextType = if (!ocrRes.isoCode.isNullOrBlank()) ocrRes.containerType else current.containerType
                        val nextValid = if (ocrRes.containerNumber.isNotBlank()) ocrRes.isIsoValid else current.isIsoValid
                        if (existing != null && current.containerNumber.isNotBlank() && nextNum != current.containerNumber) {
                            pendingContainerSuggestions[cIdx] = ContainerOcrSuggestion(
                                containerNumber = nextNum,
                                isoCode = nextIso,
                                sizeFeet = nextSize,
                                containerType = nextType,
                                isIsoValid = nextValid
                            )
                        } else {
                            containerDrafts[cIdx] = current.copy(
                                containerNumber = nextNum,
                                isoCode = nextIso,
                                sizeFeet = nextSize,
                                containerType = nextType,
                                isIsoValid = nextValid,
                                rawOcrContainer = ocrRes.containerNumber.takeIf { it.isNotBlank() } ?: current.rawOcrContainer,
                                rawOcrIso = ocrRes.isoCode?.takeIf { it.isNotBlank() } ?: current.rawOcrIso
                            )
                            pendingContainerSuggestions.remove(cIdx)
                        }
                    }
                }
            }

            isScanningGallery = false
            Toast.makeText(
                context,
                "Foto ${slotLabel(fromIdx)} & ${slotLabel(toIdx)} ditukar dan OCR diperbarui.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun performSave(shareToWa: Boolean) {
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

    fun saveAndFinish(shareToWa: Boolean) {
        if (licensePlate.isBlank()) {
            Toast.makeText(context, "Nomor polisi wajib diisi.", Toast.LENGTH_SHORT).show()
            return
        }
        if (containerDrafts.isEmpty() || containerDrafts.any { it.containerNumber.isBlank() }) {
            Toast.makeText(context, "Nomor kontainer wajib diisi.", Toast.LENGTH_SHORT).show()
            return
        }
        if (strongDuplicateMatches.isNotEmpty()) {
            pendingDuplicateConfirmShareWa = shareToWa
            return
        }
        performSave(shareToWa)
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
                    if (duplicateMatches.isNotEmpty()) {
                val isStrong = strongDuplicateMatches.isNotEmpty()
                val first = duplicateMatches.first()
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isStrong) GateColors.DangerBg else GateColors.AmberBg
                    ),
                    border = BorderStroke(
                        1.dp,
                        (if (isStrong) GateColors.DangerText else GateColors.AmberText).copy(alpha = 0.45f)
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isStrong) {
                                "Peringatan: Data Kontainer Sama Sudah Terinput!"
                            } else {
                                "Catatan: Nopol Sama Sudah Pernah ${first.existingDirection} di Shift Ini"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (isStrong) GateColors.DangerText else GateColors.AmberText
                        )
                        val desc = if (isStrong) {
                            "Kontainer ${first.matchedContainers.joinToString(", ")} sudah tercatat ${first.existingDirection} pada jam ${first.existingTime} (Nopol ${first.existingPlate}). Periksa kembali agar tidak dobel."
                        } else {
                            "Nopol ${first.existingPlate} sudah tercatat ${first.existingDirection} pada jam ${first.existingTime} di shift ini (dengan kontainer berbeda)."
                        }
                        Text(
                            text = desc,
                            fontSize = 12.sp,
                            color = GateColors.InkPrimary
                        )
                    }
                }
            }

            if (undoHistory.isNotEmpty()) {
                        IconButton(
                            onClick = { performUndo() },
                            enabled = !isSaving && !isDeleting && !isScanningGallery
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Urungkan perubahan foto",
                                tint = Color(0xFFFDE68A)
                            )
                        }
                    }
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
                        text = "Membaca ulang OCR foto...",
                        fontSize = 12.sp,
                        color = GateColors.InkSecondary
                    )
                }
            }

            if (duplicateMatches.isNotEmpty()) {
                val isStrong = strongDuplicateMatches.isNotEmpty()
                val first = duplicateMatches.first()
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isStrong) GateColors.DangerBg else GateColors.AmberBg
                    ),
                    border = BorderStroke(
                        1.dp,
                        (if (isStrong) GateColors.DangerText else GateColors.AmberText).copy(alpha = 0.45f)
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isStrong) {
                                "Peringatan: Data Kontainer Sama Sudah Terinput!"
                            } else {
                                "Catatan: Nopol Sama Sudah Pernah ${first.existingDirection} di Shift Ini"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (isStrong) GateColors.DangerText else GateColors.AmberText
                        )
                        val desc = if (isStrong) {
                            "Kontainer ${first.matchedContainers.joinToString(", ")} sudah tercatat ${first.existingDirection} pada jam ${first.existingTime} (Nopol ${first.existingPlate}). Periksa kembali agar tidak dobel."
                        } else {
                            "Nopol ${first.existingPlate} sudah tercatat ${first.existingDirection} pada jam ${first.existingTime} di shift ini (dengan kontainer berbeda)."
                        }
                        Text(
                            text = desc,
                            fontSize = 12.sp,
                            color = GateColors.InkPrimary
                        )
                    }
                }
            }

            if (undoHistory.isNotEmpty()) {
                val lastAction = undoHistory.last().actionLabel
                Card(
                    colors = CardDefaults.cardColors(containerColor = GateColors.AmberBg),
                    border = BorderStroke(1.dp, GateColors.AmberText.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Terakhir: $lastAction",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = GateColors.InkPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { performUndo() },
                            enabled = !isScanningGallery,
                            colors = ButtonDefaults.buttonColors(containerColor = GateColors.HarborNavy),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Urungkan", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            val organizerSlots = buildList {
                add(PhotoSlotItem(0, "Truk", truckPhotoPath))
                containerDrafts.forEachIndexed { idx, draft ->
                    add(PhotoSlotItem(idx + 1, "Kont. ${idx + 1}", draft.containerPhotoPath))
                }
            }
            if (organizerSlots.any { hasDisplayablePhoto(it.photoPath) }) {
                PhotoSlotOrganizerCard(
                    slots = organizerSlots,
                    enabled = !isScanningGallery,
                    onSwap = { fromIdx, toIdx -> swapPhotoSlots(fromIdx, toIdx) },
                    onPreview = { item ->
                        if (hasDisplayablePhoto(item.photoPath)) {
                            zoomPhoto = ZoomPhotoRequest(
                                title = "Foto ${item.label}",
                                filePath = item.photoPath
                            )
                        }
                    }
                )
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
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (hasDisplayablePhoto(truckPhotoPath)) {
                                OutlinedButton(
                                    onClick = { rescanTruckPhoto() },
                                    enabled = !isScanningGallery,
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Baca Ulang", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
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

                    val plateSug = pendingPlateSuggestion
                    if (!plateSug.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(GateColors.CobaltBg, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Saran OCR baru: $plateSug",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = GateColors.CobaltText,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        pushUndoSnapshot("Pakai Saran OCR Nopol")
                                        licensePlate = plateSug
                                        pendingPlateSuggestion = null
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = GateColors.HarborNavy),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text("Pakai", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                IconButton(
                                    onClick = { pendingPlateSuggestion = null },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Abaikan saran OCR",
                                        tint = GateColors.InkSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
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
                                if (hasDisplayablePhoto(draft.containerPhotoPath)) {
                                    OutlinedButton(
                                        onClick = { rescanContainerPhoto(index) },
                                        enabled = !isScanningGallery,
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 7.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("OCR", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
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
                                        onClick = {
                                            pushUndoSnapshot("Hapus Kontainer ${index + 1}")
                                            pendingContainerSuggestions.remove(index)
                                            containerDrafts.removeAt(index)
                                        }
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

                        val ctrSug = pendingContainerSuggestions[index]
                        if (ctrSug != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(GateColors.CobaltBg, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val sugText = buildString {
                                    append("Saran OCR: ${ctrSug.containerNumber}")
                                    if (ctrSug.isoCode.isNotBlank()) append(" (${ctrSug.isoCode})")
                                }
                                Text(
                                    text = sugText,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = GateColors.CobaltText,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = {
                                            pushUndoSnapshot("Pakai Saran OCR Kontainer ${index + 1}")
                                            containerDrafts[index] = draft.copy(
                                                containerNumber = ctrSug.containerNumber,
                                                isoCode = ctrSug.isoCode,
                                                sizeFeet = ctrSug.sizeFeet,
                                                containerType = ctrSug.containerType,
                                                isIsoValid = ctrSug.isIsoValid
                                            )
                                            pendingContainerSuggestions.remove(index)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = GateColors.HarborNavy),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text("Pakai", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    IconButton(
                                        onClick = { pendingContainerSuggestions.remove(index) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Abaikan saran OCR",
                                            tint = GateColors.InkSecondary,
                                            modifier = Modifier.size(16.dp)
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
                    onClick = {
                        pushUndoSnapshot("Tambah Kontainer #2")
                        containerDrafts.add(ContainerDraft(sizeFeet = ContainerSize.FT_20))
                    },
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

    val dupConfirmShare = pendingDuplicateConfirmShareWa
    if (dupConfirmShare != null && strongDuplicateMatches.isNotEmpty()) {
        val summaryLines = strongDuplicateMatches.take(3).joinToString("\n") { m ->
            "- ${m.matchedContainers.joinToString(", ")} (${m.existingDirection}, jam ${m.existingTime}, Nopol ${m.existingPlate})"
        }
        AlertDialog(
            onDismissRequest = { pendingDuplicateConfirmShareWa = null },
            title = {
                Text(
                    text = "Data Sama Terdeteksi!",
                    fontWeight = FontWeight.Bold,
                    color = GateColors.DangerText
                )
            },
            text = {
                Text(
                    text = "Nomor kontainer berikut sudah pernah terinput dengan arah yang sama di shift ini:\n\n$summaryLines\n\nYakin ingin tetap menyimpan?",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val share = dupConfirmShare
                        pendingDuplicateConfirmShareWa = null
                        performSave(share)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GateColors.DangerText)
                ) {
                    Text("Tetap Simpan", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingDuplicateConfirmShareWa = null }) {
                    Text("Batal (Cek Ulang)", fontWeight = FontWeight.SemiBold)
                }
            }
        )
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

private data class PhotoSlotItem(
    val slotIndex: Int,
    val label: String,
    val photoPath: String
)

@Composable
private fun PhotoSlotOrganizerCard(
    slots: List<PhotoSlotItem>,
    enabled: Boolean,
    onSwap: (fromIdx: Int, toIdx: Int) -> Unit,
    onPreview: (PhotoSlotItem) -> Unit
) {
    val slotRanges = remember { mutableStateMapOf<Int, ClosedFloatingPointRange<Float>>() }
    var draggingSlotIdx by remember { mutableStateOf<Int?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var hoveredTargetIdx by remember { mutableStateOf<Int?>(null) }

    fun findTargetSlot(sourceIdx: Int, offsetX: Float): Int? {
        val sourceRange = slotRanges[sourceIdx] ?: return null
        val draggedCenter = (sourceRange.start + sourceRange.endInclusive) / 2f + offsetX
        for ((idx, range) in slotRanges) {
            if (idx != sourceIdx && draggedCenter in range) {
                return idx
            }
        }
        return null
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Atur Posisi Foto",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = GateColors.InkPrimary
                    )
                    Text(
                        text = "Geser (drag) foto ke kiri/kanan untuk menukar slot & membaca ulang OCR.",
                        fontSize = 11.sp,
                        color = GateColors.InkSecondary
                    )
                }

                if (slots.size >= 2) {
                    OutlinedButton(
                        onClick = { onSwap(0, 1) },
                        enabled = enabled && (hasDisplayablePhoto(slots[0].photoPath) || hasDisplayablePhoto(slots[1].photoPath)),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = "Tukar foto Truk dan Kontainer 1",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Tukar", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                slots.forEach { slot ->
                    val hasPhoto = hasDisplayablePhoto(slot.photoPath)
                    val isDragging = draggingSlotIdx == slot.slotIndex
                    val isDropTarget = hoveredTargetIdx == slot.slotIndex && draggingSlotIdx != null

                    val badgeBg = when (slot.slotIndex) {
                        0 -> GateColors.HarborNavy
                        1 -> GateColors.CargoOrange
                        else -> GateColors.CobaltText
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(108.dp)
                            .zIndex(if (isDragging) 10f else 0f)
                            .onGloballyPositioned { coords ->
                                val x = coords.positionInParent().x
                                slotRanges[slot.slotIndex] = x..(x + coords.size.width.toFloat())
                            }
                            .graphicsLayer {
                                if (isDragging) {
                                    translationX = dragOffsetX
                                    scaleX = 1.06f
                                    scaleY = 1.06f
                                    shadowElevation = 12f
                                }
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                when {
                                    isDropTarget -> GateColors.CargoOrange.copy(alpha = 0.14f)
                                    else -> GateColors.PaperBg
                                }
                            )
                            .border(
                                width = if (isDragging || isDropTarget) 2.dp else 1.dp,
                                color = when {
                                    isDropTarget -> GateColors.CargoOrange
                                    isDragging -> GateColors.HarborNavy
                                    else -> GateColors.BorderSlate
                                },
                                shape = RoundedCornerShape(10.dp)
                            )
                            .pointerInput(slot.slotIndex, hasPhoto, enabled) {
                                if (!enabled || !hasPhoto) return@pointerInput
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        draggingSlotIdx = slot.slotIndex
                                        dragOffsetX = 0f
                                        hoveredTargetIdx = null
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetX += dragAmount
                                        hoveredTargetIdx = findTargetSlot(slot.slotIndex, dragOffsetX)
                                    },
                                    onDragEnd = {
                                        val target = hoveredTargetIdx
                                        draggingSlotIdx = null
                                        dragOffsetX = 0f
                                        hoveredTargetIdx = null
                                        if (target != null && target != slot.slotIndex) {
                                            onSwap(slot.slotIndex, target)
                                        }
                                    },
                                    onDragCancel = {
                                        draggingSlotIdx = null
                                        dragOffsetX = 0f
                                        hoveredTargetIdx = null
                                    }
                                )
                            }
                            .clickable(enabled = hasPhoto && draggingSlotIdx == null) {
                                onPreview(slot)
                            }
                    ) {
                        if (hasPhoto) {
                            AsyncImage(
                                model = toCoilPhotoModel(slot.photoPath),
                                contentDescription = "Geser atau perbesar foto ${slot.label}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isDropTarget) "Lepas di sini" else "Kosong",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isDropTarget) GateColors.CargoOrange else GateColors.InkSecondary
                                )
                            }
                        }

                        // Top slot badge + drag grip indicator
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .background(Color.Black.copy(alpha = 0.56f))
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(badgeBg, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = slot.label,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (hasPhoto) {
                                Icon(
                                    imageVector = Icons.Default.DragIndicator,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        if (isDropTarget && hasPhoto) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(GateColors.CargoOrange.copy(alpha = 0.32f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(GateColors.CargoOrange, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "Lepas & Tukar",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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
