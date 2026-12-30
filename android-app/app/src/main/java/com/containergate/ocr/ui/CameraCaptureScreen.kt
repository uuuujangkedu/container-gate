package com.containergate.ocr.ui

import android.Manifest
import android.content.pm.PackageManager
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.Toast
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.containergate.ocr.media.PrivatePhotoStorage
import com.containergate.ocr.ocr.ContainerOcrResult
import com.containergate.ocr.ocr.LicensePlateOcrResult
import com.containergate.ocr.ocr.OcrProcessor
import com.containergate.ocr.ui.theme.GateColors
import kotlinx.coroutines.Dispatchers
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

private enum class CaptureStep {
    TRUCK,
    CONTAINER_1,
    CONTAINER_2
}

@Composable
fun CameraCaptureScreen(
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

    var currentStep by remember { mutableStateOf(CaptureStep.TRUCK) }
    var truckFile by remember { mutableStateOf<File?>(null) }
    var container1File by remember { mutableStateOf<File?>(null) }
    var container2File by remember { mutableStateOf<File?>(null) }
    var previewFile by remember { mutableStateOf<File?>(null) }

    var isTorchOn by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var isCapturing by remember { mutableStateOf(false) }
    var isProcessingOcr by remember { mutableStateOf(false) }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isCapturing = true
        val prefix = when (currentStep) {
            CaptureStep.TRUCK -> "truck"
            CaptureStep.CONTAINER_1 -> "ctr1"
            CaptureStep.CONTAINER_2 -> "ctr2"
        }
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

    fun openGalleryPicker() {
        galleryPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun finishAndRunOcr() {
        val tFile = truckFile
        val c1File = container1File
        val c2File = container2File
        isProcessingOcr = true
        scope.launch {
            val plateRes = if (tFile != null && tFile.exists()) {
                runCatching { ocrProcessor.scanLicensePlate(tFile) }.getOrDefault(LicensePlateOcrResult())
            } else {
                LicensePlateOcrResult()
            }
            val c1Res = if (c1File != null && c1File.exists()) {
                runCatching { ocrProcessor.scanContainer(c1File) }.getOrDefault(ContainerOcrResult())
            } else {
                ContainerOcrResult()
            }
            val c2Res = if (c2File != null && c2File.exists()) {
                runCatching { ocrProcessor.scanContainer(c2File) }.getOrDefault(ContainerOcrResult())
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
                    text = "ContainerGate OCR membutuhkan akses kamera untuk memotret nopol truk dan kode kontainer, atau Anda bisa memilih foto dari galeri.",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp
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
                    Text("Pilih Foto dari Galeri")
                }
                OutlinedButton(
                    onClick = {
                        onCaptureComplete(
                            CaptureBundleResult(
                                truckPhotoPath = "",
                                container1PhotoPath = "",
                                container2PhotoPath = null,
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

    val stepTitle = when (currentStep) {
        CaptureStep.TRUCK -> "Langkah 1/2: Foto Truk & Nopol"
        CaptureStep.CONTAINER_1 -> "Langkah 2/2: Foto Kontainer 1"
        CaptureStep.CONTAINER_2 -> "Foto Kontainer 2 (Truk Combo)"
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

            DisposableEffect(lifecycleOwner, currentStep) {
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

            // Top overlay bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.6f))
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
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

                Text(
                    text = stepTitle,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )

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

            // Bottom camera controls (1x/2x/3x zoom pills + shutter)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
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
                            modifier = Modifier.height(36.dp)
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
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = "Pilih foto dari galeri",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Galeri", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .border(4.dp, Color.White, CircleShape)
                            .padding(6.dp)
                    ) {
                        Button(
                            onClick = {
                                val capture = imageCapture ?: return@Button
                                if (isCapturing) return@Button
                                isCapturing = true
                                val prefix = when (currentStep) {
                                    CaptureStep.TRUCK -> "truck"
                                    CaptureStep.CONTAINER_1 -> "ctr1"
                                    CaptureStep.CONTAINER_2 -> "ctr2"
                                }
                                val targetFile = photoStorage.createTempCaptureFile(prefix)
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
                                                previewFile = targetFile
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
                            enabled = !isCapturing,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                            modifier = Modifier.fillMaxSize()
                        ) {}
                    }

                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        } else {
            // WhatsApp-style Photo Preview / Retake Screen
            val activePreview = previewFile!!
            AsyncImage(
                model = activePreview,
                contentDescription = "Pratinjau foto hasil tangkapan",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.68f))
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "Pratinjau - $stepTitle",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.8f))
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        photoStorage.deletePhotoIfExists(activePreview.absolutePath)
                        previewFile = null
                    },
                    border = BorderStroke(1.dp, Color.White),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Ulangi", fontWeight = FontWeight.Bold)
                }

                when (currentStep) {
                    CaptureStep.TRUCK -> {
                        Button(
                            onClick = {
                                truckFile = activePreview
                                previewFile = null
                                currentStep = CaptureStep.CONTAINER_1
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(50.dp)
                        ) {
                            Text("Foto Kontainer", fontWeight = FontWeight.Bold)
                        }
                    }

                    CaptureStep.CONTAINER_1 -> {
                        OutlinedButton(
                            onClick = {
                                container1File = activePreview
                                previewFile = null
                                currentStep = CaptureStep.CONTAINER_2
                            },
                            border = BorderStroke(1.dp, Color(0xFFFDBA74)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFDBA74)),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(50.dp)
                        ) {
                            Text("+ Kontainer 2", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Button(
                            onClick = {
                                container1File = activePreview
                                finishAndRunOcr()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(50.dp)
                        ) {
                            Text("Lanjut", fontWeight = FontWeight.Bold)
                        }
                    }

                    CaptureStep.CONTAINER_2 -> {
                        Button(
                            onClick = {
                                container2File = activePreview
                                finishAndRunOcr()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                            modifier = Modifier
                                .weight(1.5f)
                                .height(50.dp)
                        ) {
                            Text("Lanjut & OCR", fontWeight = FontWeight.Bold)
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
