package com.containergate.ocr.ui

import android.Manifest
import android.content.pm.PackageManager
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.containergate.ocr.data.local.DirectionType
import com.containergate.ocr.data.repository.GateRepository
import com.containergate.ocr.media.PrivatePhotoStorage
import com.containergate.ocr.ocr.ContainerOcrResult
import com.containergate.ocr.ocr.LicensePlateOcrResult
import com.containergate.ocr.ocr.OcrProcessor
import com.containergate.ocr.ui.theme.GateColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

data class CaptureBundleResult(
    val truckPhotoPath: String,
    val container1PhotoPath: String,
    val container2PhotoPath: String?,
    val plateOcr: LicensePlateOcrResult,
    val container1Ocr: ContainerOcrResult,
    val container2Ocr: ContainerOcrResult?
)

private enum class CaptureSlot(val shortLabel: String, val fullLabel: String, val filePrefix: String) {
    AUTO("Auto AI", "Mode Auto AI (Foto Bebas)", "gate"),
    TRUCK("Truk", "Foto Truk & Nopol", "truck"),
    CONTAINER_1("Kont. 1", "Foto Kontainer 1", "ctr1"),
    CONTAINER_2("Kont. 2", "Foto Kontainer 2 (Combo)", "ctr2")
}

@Composable
fun CameraCaptureScreen(
    initialDirection: String = DirectionType.IN,
    repository: GateRepository,
    photoStorage: PrivatePhotoStorage,
    ocrProcessor: OcrProcessor,
    onCancel: () -> Unit,
    onCaptureComplete: (CaptureBundleResult) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var activeSlot by remember { mutableStateOf(CaptureSlot.AUTO) }
    var autoFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var truckFile by remember { mutableStateOf<File?>(null) }
    var container1File by remember { mutableStateOf<File?>(null) }
    var container2File by remember { mutableStateOf<File?>(null) }
    var previewFile by remember { mutableStateOf<File?>(null) }

    var isTorchOn by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var isCapturing by remember { mutableStateOf(false) }
    var showShutterFlash by remember { mutableStateOf(false) }
    var isProcessingOcr by remember { mutableStateOf(false) }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    fun getFileForSlot(slot: CaptureSlot): File? = when (slot) {
        CaptureSlot.AUTO -> null
        CaptureSlot.TRUCK -> truckFile
        CaptureSlot.CONTAINER_1 -> container1File
        CaptureSlot.CONTAINER_2 -> container2File
    }

    fun assignFileToSlot(slot: CaptureSlot, file: File?) {
        when (slot) {
            CaptureSlot.AUTO -> {
                if (file != null && autoFiles.none { it.absolutePath == file.absolutePath }) {
                    autoFiles = (autoFiles + file).take(3)
                }
            }
            CaptureSlot.TRUCK -> truckFile = file
            CaptureSlot.CONTAINER_1 -> container1File = file
            CaptureSlot.CONTAINER_2 -> container2File = file
        }
    }

    fun commitPreviewToActiveSlot() {
        val currentPreview = previewFile ?: return
        assignFileToSlot(activeSlot, currentPreview)
        previewFile = null
    }

    val capturedCount = autoFiles.size + listOfNotNull(truckFile, container1File, container2File).size

    BackHandler(enabled = !isProcessingOcr) {
        val currentPreview = previewFile
        if (currentPreview != null) {
            val isAlreadySaved = (activeSlot == CaptureSlot.AUTO && autoFiles.any { it.absolutePath == currentPreview.absolutePath }) ||
                getFileForSlot(activeSlot)?.absolutePath == currentPreview.absolutePath
            if (!isAlreadySaved) {
                photoStorage.deletePhotoIfExists(currentPreview.absolutePath)
            }
            previewFile = null
        } else {
            onCancel()
        }
    }

    fun finishAndRunOcr(includeActivePreview: Boolean = false) {
        isProcessingOcr = true
        scope.launch {
            val knownPlates = runCatching { repository.getKnownFleetPlates() }.getOrDefault(emptySet())
            val learnedPrefixes = runCatching { repository.getLearnedContainerPrefixes() }.getOrDefault(emptySet())

            val collectedAuto = buildList {
                addAll(autoFiles)
                if (includeActivePreview && activeSlot == CaptureSlot.AUTO && previewFile != null) {
                    if (none { it.absolutePath == previewFile!!.absolutePath }) add(previewFile!!)
                }
            }
            val tFile = if (includeActivePreview && activeSlot == CaptureSlot.TRUCK) previewFile else truckFile
            val c1File = if (includeActivePreview && activeSlot == CaptureSlot.CONTAINER_1) previewFile else container1File
            val c2File = if (includeActivePreview && activeSlot == CaptureSlot.CONTAINER_2) previewFile else container2File

            if (collectedAuto.isNotEmpty() && tFile == null && c1File == null && c2File == null) {
                // Full ML Auto-Classification: Truk vs Kontainer 1 vs Kontainer 2 assigned automatically
                val classified = ocrProcessor.classifyAndScanPhotos(
                    photos = collectedAuto,
                    knownPlates = knownPlates,
                    learnedPrefixes = learnedPrefixes
                )
                isProcessingOcr = false
                onCaptureComplete(
                    CaptureBundleResult(
                        truckPhotoPath = classified.truckPhotoPath,
                        container1PhotoPath = classified.container1PhotoPath,
                        container2PhotoPath = classified.container2PhotoPath,
                        plateOcr = classified.plateOcr,
                        container1Ocr = classified.container1Ocr,
                        container2Ocr = classified.container2Ocr
                    )
                )
                return@launch
            }

            // Explicit slot mode (still boosted by contrast preprocessing, ISO Beam Search, Fleet Memory & LiteRT)
            val plateRes = if (tFile != null && tFile.exists()) {
                runCatching { ocrProcessor.scanLicensePlate(tFile, knownPlates) }.getOrDefault(LicensePlateOcrResult())
            } else {
                LicensePlateOcrResult()
            }
            val c1Res = if (c1File != null && c1File.exists()) {
                runCatching { ocrProcessor.scanContainer(c1File, learnedPrefixes) }.getOrDefault(ContainerOcrResult())
            } else {
                ContainerOcrResult()
            }
            val c2Res = if (c2File != null && c2File.exists()) {
                runCatching { ocrProcessor.scanContainer(c2File, learnedPrefixes) }.getOrDefault(ContainerOcrResult())
            } else {
                null
            }
            isProcessingOcr = false
            onCaptureComplete(
                CaptureBundleResult(
                    truckPhotoPath = tFile?.absolutePath.orEmpty(),
                    container1PhotoPath = c1File?.absolutePath.orEmpty(),
                    container2PhotoPath = c2File?.absolutePath,
                    plateOcr = plateRes,
                    container1Ocr = c1Res,
                    container2Ocr = c2Res
                )
            )
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isCapturing = true
        val prefix = activeSlot.filePrefix
        scope.launch {
            val imported = withContext(Dispatchers.IO) {
                photoStorage.importFromUri(uri, prefix)
            }
            isCapturing = false
            if (imported != null) {
                previewFile = imported
            } else {
                Toast.makeText(context, "Gagal membaca foto dari galeri.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val multiGalleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(3)
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        isProcessingOcr = true
        scope.launch {
            val importedFiles = withContext(Dispatchers.IO) {
                uris.take(3).mapIndexedNotNull { idx, uri ->
                    photoStorage.importFromUri(uri, "auto_${idx + 1}")
                }
            }
            if (importedFiles.isEmpty()) {
                isProcessingOcr = false
                Toast.makeText(context, "Gagal membaca foto dari galeri.", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val combinedFiles = if (autoFiles.size >= 3) {
                importedFiles.take(3)
            } else {
                (autoFiles + importedFiles).take(3)
            }
            val knownPlates = runCatching { repository.getKnownFleetPlates() }.getOrDefault(emptySet())
            val learnedPrefixes = runCatching { repository.getLearnedContainerPrefixes() }.getOrDefault(emptySet())
            val classified = ocrProcessor.classifyAndScanPhotos(
                photos = combinedFiles,
                knownPlates = knownPlates,
                learnedPrefixes = learnedPrefixes
            )
            isProcessingOcr = false
            onCaptureComplete(
                CaptureBundleResult(
                    truckPhotoPath = classified.truckPhotoPath,
                    container1PhotoPath = classified.container1PhotoPath,
                    container2PhotoPath = classified.container2PhotoPath,
                    plateOcr = classified.plateOcr,
                    container1Ocr = classified.container1Ocr,
                    container2Ocr = classified.container2Ocr
                )
            )
        }
    }

    fun openGalleryPicker() {
        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        if (activeSlot == CaptureSlot.AUTO) {
            multiGalleryPickerLauncher.launch(request)
        } else {
            galleryPickerLauncher.launch(request)
        }
    }

    if (!hasCameraPermission && previewFile == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(GateColors.HarborNavy)
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Izin Kamera Diperlukan",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Text(
                    text = "ContainerGate OCR membutuhkan akses kamera untuk memotret truk dan kontainer, atau pilih slot di bawah untuk mengambil foto dari galeri.",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp
                )

                SlotSelectorRow(
                    activeSlot = activeSlot,
                    autoCount = autoFiles.size,
                    hasTruck = truckFile != null,
                    hasContainer1 = container1File != null,
                    hasContainer2 = container2File != null,
                    onSelectSlot = { slot ->
                        activeSlot = slot
                        getFileForSlot(slot)?.let { previewFile = it }
                    }
                )

                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange)
                ) {
                    Text("Izinkan Kamera")
                }
                OutlinedButton(
                    onClick = { openGalleryPicker() },
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (activeSlot == CaptureSlot.AUTO) {
                            "Pilih 1-3 Foto dari Galeri (Auto AI)"
                        } else {
                            "Pilih ${activeSlot.shortLabel} dari Galeri"
                        }
                    )
                }
                if (capturedCount > 0) {
                    Button(
                        onClick = { finishAndRunOcr(includeActivePreview = false) },
                        colors = ButtonDefaults.buttonColors(containerColor = GateColors.EmeraldText)
                    ) {
                        Text("Lanjut & OCR ($capturedCount foto)")
                    }
                }
                OutlinedButton(
                    onClick = {
                        onCaptureComplete(
                            CaptureBundleResult(
                                truckPhotoPath = truckFile?.absolutePath.orEmpty(),
                                container1PhotoPath = container1File?.absolutePath.orEmpty(),
                                container2PhotoPath = container2File?.absolutePath,
                                plateOcr = LicensePlateOcrResult(),
                                container1Ocr = ContainerOcrResult(),
                                container2Ocr = null
                            )
                        )
                    },
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text("Input Manual Tanpa Foto")
                }
                OutlinedButton(
                    onClick = onCancel,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text("Kembali")
                }
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (previewFile == null) {
            // Live CameraX Preview
            val previewView = remember {
                PreviewView(context).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }
            }

            DisposableEffect(lifecycleOwner) {
                val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                val executor = ContextCompat.getMainExecutor(context)
                val listener = Runnable {
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    try {
                        cameraProvider.unbindAll()
                        val camera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            capture
                        )
                        boundCamera = camera
                        imageCapture = capture
                        camera.cameraControl.setZoomRatio(zoomRatio)
                        camera.cameraControl.enableTorch(isTorchOn)
                    } catch (e: Exception) {
                        Toast.makeText(context, "Kamera gagal dibuka: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
                cameraProviderFuture.addListener(listener, executor)
                onDispose {
                    runCatching { cameraProviderFuture.get().unbindAll() }
                }
            }

            AndroidView(
                factory = { ctx ->
                    val scaleDetector = ScaleGestureDetector(
                        ctx,
                        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                            override fun onScale(detector: ScaleGestureDetector): Boolean {
                                val cam = boundCamera ?: return false
                                val maxZoom = cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 4f
                                val next = (zoomRatio * detector.scaleFactor).coerceIn(1f, maxZoom)
                                zoomRatio = next
                                cam.cameraControl.setZoomRatio(next)
                                return true
                            }
                        }
                    )
                    previewView.setOnTouchListener { view, event ->
                        scaleDetector.onTouchEvent(event)
                        if (event.action == MotionEvent.ACTION_UP && !scaleDetector.isInProgress) {
                            val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                            val action = FocusMeteringAction.Builder(point)
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            boundCamera?.cameraControl?.startFocusAndMetering(action)
                            view.performClick()
                        }
                        true
                    }
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            if (showShutterFlash) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.45f))
                )
            }

            // Top overlay bar with flexible slot selector (Truk / Kont. 1 / Kont. 2)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.64f))
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Batal scan",
                            tint = Color.White
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        val isInDir = initialDirection == DirectionType.IN
                        Box(
                            modifier = Modifier
                                .background(
                                    if (isInDir) GateColors.EmeraldText else GateColors.CobaltText,
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = initialDirection,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = if (activeSlot == CaptureSlot.AUTO) {
                                "Auto AI (${autoFiles.size}/3) • Jepret Langsung"
                            } else {
                                activeSlot.fullLabel
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = {
                            isTorchOn = !isTorchOn
                            boundCamera?.cameraControl?.enableTorch(isTorchOn)
                        }
                    ) {
                        Icon(
                            imageVector = if (isTorchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            contentDescription = if (isTorchOn) "Matikan lampu flash" else "Nyalakan lampu flash",
                            tint = if (isTorchOn) Color(0xFFFCD34D) else Color.White
                        )
                    }
                }

                SlotSelectorRow(
                    activeSlot = activeSlot,
                    autoCount = autoFiles.size,
                    hasTruck = truckFile != null,
                    hasContainer1 = container1File != null,
                    hasContainer2 = container2File != null,
                    onSelectSlot = { slot ->
                        activeSlot = slot
                        getFileForSlot(slot)?.let { existing ->
                            if (existing.exists()) previewFile = existing
                        }
                    }
                )
            }

            // Bottom camera controls (thumbnail strip for Auto AI + 1x/2x/3x zoom pills + Galeri + shutter + AI OCR)
            val isAutoFull = activeSlot == CaptureSlot.AUTO && autoFiles.size >= 3
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeSlot == CaptureSlot.AUTO) {
                    if (autoFiles.isNotEmpty()) {
                        AutoPhotoThumbnailStrip(
                            files = autoFiles,
                            onPreview = { file -> previewFile = file },
                            onDelete = { file ->
                                autoFiles = autoFiles.filterNot { it.absolutePath == file.absolutePath }
                                photoStorage.deletePhotoIfExists(file.absolutePath)
                            }
                        )
                    }
                    Text(
                        text = when {
                            autoFiles.isEmpty() -> "Jepret langsung 2-3 foto tanpa jeda, lalu ketuk AI OCR"
                            autoFiles.size < 3 -> "${autoFiles.size}/3 foto tersimpan. Jepret lagi atau ketuk AI OCR"
                            else -> "3/3 foto siap. Ketuk AI OCR atau hapus foto untuk ulangi"
                        },
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(1f to "1x", 2f to "2x", 3f to "3x").forEach { (ratio, label) ->
                        val active = kotlin.math.abs(zoomRatio - ratio) < 0.25f
                        Button(
                            onClick = {
                                val maxZ = boundCamera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 4f
                                val clamped = ratio.coerceAtMost(maxZ)
                                zoomRatio = clamped
                                boundCamera?.cameraControl?.setZoomRatio(clamped)
                            },
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) GateColors.CargoOrange else Color.White.copy(alpha = 0.2f),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        OutlinedButton(
                            onClick = { openGalleryPicker() },
                            enabled = !isCapturing,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = "Pilih foto dari galeri",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("Galeri", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .border(
                                width = 4.dp,
                                color = if (isAutoFull) Color.White.copy(alpha = 0.45f) else Color.White,
                                shape = CircleShape
                            )
                            .padding(6.dp)
                    ) {
                        Button(
                            onClick = {
                                val capture = imageCapture ?: return@Button
                                if (isCapturing || isAutoFull) return@Button
                                isCapturing = true
                                val currentSlot = activeSlot
                                val targetFile = photoStorage.createTempCaptureFile(currentSlot.filePrefix)
                                val outputOpts = ImageCapture.OutputFileOptions.Builder(targetFile).build()
                                capture.takePicture(
                                    outputOpts,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    photoStorage.compressAndNormalizeInPlace(targetFile)
                                                }
                                                isCapturing = false
                                                if (currentSlot == CaptureSlot.AUTO) {
                                                    assignFileToSlot(CaptureSlot.AUTO, targetFile)
                                                    showShutterFlash = true
                                                    delay(110)
                                                    showShutterFlash = false
                                                } else {
                                                    previewFile = targetFile
                                                }
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            isCapturing = false
                                            Toast.makeText(
                                                context,
                                                "Gagal mengambil foto: ${exception.message}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                            },
                            enabled = !isCapturing && !isAutoFull,
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                disabledContainerColor = Color.White.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            when {
                                isCapturing -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 2.5.dp,
                                        color = GateColors.HarborNavy
                                    )
                                }
                                isAutoFull -> {
                                    Text(
                                        text = "3/3",
                                        color = GateColors.HarborNavy,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        if (activeSlot == CaptureSlot.AUTO && autoFiles.isNotEmpty()) {
                            Button(
                                onClick = { finishAndRunOcr(includeActivePreview = false) },
                                enabled = !isCapturing,
                                colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(
                                    text = "AI OCR (${autoFiles.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else if (capturedCount > 0) {
                            Button(
                                onClick = { finishAndRunOcr(includeActivePreview = false) },
                                enabled = !isCapturing,
                                colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(
                                    text = "Lanjut ($capturedCount)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Photo Preview / Retake Screen (supports inspecting Auto AI shots or manual slot confirmation)
            val activePreview = previewFile!!
            val autoPreviewIndex = autoFiles.indexOfFirst { it.absolutePath == activePreview.absolutePath }
            val willHaveTruck = truckFile != null || activeSlot == CaptureSlot.TRUCK
            val willHaveC1 = container1File != null || activeSlot == CaptureSlot.CONTAINER_1
            val willHaveC2 = container2File != null || activeSlot == CaptureSlot.CONTAINER_2

            AsyncImage(
                model = activePreview,
                contentDescription = "Pratinjau foto ${activeSlot.fullLabel}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.7f))
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (activeSlot == CaptureSlot.AUTO && autoPreviewIndex >= 0) {
                        "Foto ${autoPreviewIndex + 1} dari ${autoFiles.size} (Auto AI)"
                    } else {
                        "Pratinjau - ${activeSlot.fullLabel}"
                    },
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                TextButton(
                    onClick = { finishAndRunOcr(includeActivePreview = true) }
                ) {
                    Text(
                        text = "Langsung OCR",
                        color = Color(0xFFFDBA74),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.82f))
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeSlot == CaptureSlot.AUTO) {
                    val totalAutoCount = if (autoPreviewIndex >= 0) autoFiles.size else (autoFiles.size + 1).coerceAtMost(3)
                    OutlinedButton(
                        onClick = {
                            autoFiles = autoFiles.filterNot { it.absolutePath == activePreview.absolutePath }
                            photoStorage.deletePhotoIfExists(activePreview.absolutePath)
                            previewFile = null
                        },
                        border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFCA5A5)),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Hapus", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            if (autoPreviewIndex < 0) {
                                commitPreviewToActiveSlot()
                            } else {
                                previewFile = null
                            }
                        },
                        border = BorderStroke(1.dp, Color.White),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .height(50.dp)
                    ) {
                        Text("Kamera", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Button(
                        onClick = { finishAndRunOcr(includeActivePreview = true) },
                        colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(50.dp)
                    ) {
                        Text("AI OCR ($totalAutoCount)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            val wasSaved = getFileForSlot(activeSlot)?.absolutePath == activePreview.absolutePath
                            if (wasSaved) assignFileToSlot(activeSlot, null)
                            photoStorage.deletePhotoIfExists(activePreview.absolutePath)
                            previewFile = null
                        },
                        border = BorderStroke(1.dp, Color.White),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Ulangi", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }

                    // Offer optional + Kont. 2 whenever Kont. 1 is already captured/previewed and Kont. 2 is still empty
                    if (willHaveC1 && !willHaveC2) {
                        OutlinedButton(
                            onClick = {
                                commitPreviewToActiveSlot()
                                activeSlot = CaptureSlot.CONTAINER_2
                            },
                            border = BorderStroke(1.dp, Color(0xFFFDBA74)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFDBA74)),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(50.dp)
                        ) {
                            Text("+ Kont. 2", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    // Smart primary next action based on whichever core photo is still missing
                    when {
                        !willHaveC1 -> {
                            Button(
                                onClick = {
                                    commitPreviewToActiveSlot()
                                    activeSlot = CaptureSlot.CONTAINER_1
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .height(50.dp)
                            ) {
                                Text("Foto Kontainer", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }

                        !willHaveTruck -> {
                            Button(
                                onClick = {
                                    commitPreviewToActiveSlot()
                                    activeSlot = CaptureSlot.TRUCK
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .height(50.dp)
                            ) {
                                Text("Foto Truk", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }

                        else -> {
                            Button(
                                onClick = { finishAndRunOcr(includeActivePreview = true) },
                                colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .height(50.dp)
                            ) {
                                Text("Lanjut & OCR", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        if (isProcessingOcr) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = GateColors.CargoOrange)
                    Text(
                        text = "Membaca Nopol & Kode ISO Kontainer...",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun AutoPhotoThumbnailStrip(
    files: List<File>,
    onPreview: (File) -> Unit,
    onDelete: (File) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        files.forEachIndexed { index, file ->
            Box(
                modifier = Modifier.size(72.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .align(Alignment.BottomStart)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                        .clickable { onPreview(file) }
                ) {
                    AsyncImage(
                        model = file,
                        contentDescription = "Lihat foto ${index + 1}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(3.dp)
                            .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "${index + 1}",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .align(Alignment.TopEnd)
                        .clickable { onDelete(file) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(GateColors.DangerText)
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Hapus foto ${index + 1}",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotSelectorRow(
    activeSlot: CaptureSlot,
    autoCount: Int,
    hasTruck: Boolean,
    hasContainer1: Boolean,
    hasContainer2: Boolean,
    onSelectSlot: (CaptureSlot) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        CaptureSlot.entries.forEach { slot ->
            val selected = activeSlot == slot
            val captured = when (slot) {
                CaptureSlot.AUTO -> autoCount > 0
                CaptureSlot.TRUCK -> hasTruck
                CaptureSlot.CONTAINER_1 -> hasContainer1
                CaptureSlot.CONTAINER_2 -> hasContainer2
            }
            val bg = when {
                selected -> GateColors.CargoOrange
                captured -> GateColors.EmeraldText.copy(alpha = 0.85f)
                else -> Color.White.copy(alpha = 0.16f)
            }
            val labelText = if (slot == CaptureSlot.AUTO && autoCount > 0) {
                "Auto ($autoCount)"
            } else {
                slot.shortLabel
            }
            Button(
                onClick = { onSelectSlot(slot) },
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = bg,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
            ) {
                if (captured && slot != CaptureSlot.AUTO) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                }
                Text(
                    text = labelText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}
