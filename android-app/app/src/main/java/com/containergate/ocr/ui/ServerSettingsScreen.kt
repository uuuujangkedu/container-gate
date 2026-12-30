package com.containergate.ocr.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.containergate.ocr.BuildConfig
import com.containergate.ocr.data.local.UserSessionState
import com.containergate.ocr.data.repository.GateRepository
import com.containergate.ocr.ui.theme.GateColors
import com.containergate.ocr.update.AppReleaseInfo
import com.containergate.ocr.update.AppUpdateManager
import com.containergate.ocr.update.InstallLaunchResult
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerSettingsScreen(
    session: UserSessionState,
    repository: GateRepository,
    appUpdateManager: AppUpdateManager,
    canNavigateBack: Boolean,
    onAuthenticated: () -> Unit,
    onBack: () -> Unit
) {
    var serverUrl by remember(session.serverUrl) { mutableStateOf(session.serverUrl) }
    var email by remember(session.userEmail) { mutableStateOf(session.userEmail) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var offlineOfficerName by remember(session.officerName) {
        mutableStateOf(session.officerName.ifBlank { "Petugas Gerbang" })
    }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var downloadedApkFile by remember { mutableStateOf<File?>(null) }

    var showAccountEditor by remember { mutableStateOf(false) }
    var editName by remember(session.officerName) { mutableStateOf(session.officerName) }
    var editEmail by remember(session.userEmail) { mutableStateOf(session.userEmail) }
    var currentPasswordInput by remember { mutableStateOf("") }
    var newPasswordInput by remember { mutableStateOf("") }
    var confirmNewPasswordInput by remember { mutableStateOf("") }
    var showCurrentPassword by remember { mutableStateOf(false) }
    var showNewPassword by remember { mutableStateOf(false) }
    var isSavingAccount by remember { mutableStateOf(false) }
    var accountFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = GateColors.PaperBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Koneksi Server & Akun",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                navigationIcon = {
                    if (canNavigateBack) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali",
                                tint = Color.White
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = GateColors.HarborNavy,
                    titleContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (session.isAuthenticated) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = GateColors.EmeraldBg),
                    border = BorderStroke(1.dp, GateColors.EmeraldText.copy(alpha = 0.3f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Terhubung ke PocketBase",
                            fontWeight = FontWeight.Bold,
                            color = GateColors.EmeraldText,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Petugas: ${session.officerName} (${session.userRole})",
                            color = GateColors.InkPrimary,
                            fontSize = 13.sp
                        )
                        Text(
                            text = session.normalizedServerUrl,
                            fontFamily = FontFamily.Monospace,
                            color = GateColors.InkSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    showAccountEditor = !showAccountEditor
                                    accountFeedback = null
                                },
                                border = BorderStroke(1.dp, GateColors.HarborNavy),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = GateColors.HarborNavy)
                            ) {
                                Text(if (showAccountEditor) "Tutup Ubah Akun" else "Ubah Email / Sandi")
                            }
                            OutlinedButton(
                                onClick = {
                                    repository.logout()
                                },
                                border = BorderStroke(1.dp, GateColors.DangerText),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = GateColors.DangerText)
                            ) {
                                Text("Keluar")
                            }
                        }
                    }
                }

                if (showAccountEditor) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = GateColors.CardSurface),
                        border = BorderStroke(1.dp, GateColors.BorderSlate),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Ubah Email & Kata Sandi",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = GateColors.InkPrimary
                            )
                            Text(
                                text = "Masukkan kata sandi saat ini untuk mengonfirmasi perubahan email, nama, atau kata sandi baru.",
                                fontSize = 12.sp,
                                color = GateColors.InkSecondary
                            )

                            accountFeedback?.let { (ok, msg) ->
                                Text(
                                    text = msg,
                                    fontSize = 13.sp,
                                    color = if (ok) GateColors.EmeraldText else GateColors.DangerText,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (ok) GateColors.EmeraldBg else GateColors.DangerBg,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .padding(10.dp)
                                )
                            }

                            OutlinedTextField(
                                value = editName,
                                onValueChange = { editName = it },
                                label = { Text("Nama Petugas") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = editEmail,
                                onValueChange = { editEmail = it },
                                label = { Text("Email Akun") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = currentPasswordInput,
                                onValueChange = { currentPasswordInput = it },
                                label = { Text("Kata Sandi Saat Ini (wajib)") },
                                singleLine = true,
                                visualTransformation = if (showCurrentPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(onClick = { showCurrentPassword = !showCurrentPassword }) {
                                        Icon(
                                            imageVector = if (showCurrentPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showCurrentPassword) "Sembunyikan kata sandi" else "Tampilkan kata sandi"
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = newPasswordInput,
                                onValueChange = { newPasswordInput = it },
                                label = { Text("Kata Sandi Baru (opsional, min. 8 karakter)") },
                                singleLine = true,
                                visualTransformation = if (showNewPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(onClick = { showNewPassword = !showNewPassword }) {
                                        Icon(
                                            imageVector = if (showNewPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showNewPassword) "Sembunyikan kata sandi baru" else "Tampilkan kata sandi baru"
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (newPasswordInput.isNotEmpty()) {
                                OutlinedTextField(
                                    value = confirmNewPasswordInput,
                                    onValueChange = { confirmNewPasswordInput = it },
                                    label = { Text("Konfirmasi Kata Sandi Baru") },
                                    singleLine = true,
                                    visualTransformation = if (showNewPassword) {
                                        VisualTransformation.None
                                    } else {
                                        PasswordVisualTransformation()
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Button(
                                onClick = {
                                    if (currentPasswordInput.isBlank()) {
                                        accountFeedback = false to "Kata sandi saat ini wajib diisi."
                                        return@Button
                                    }
                                    if (newPasswordInput.isNotEmpty() && newPasswordInput.length < 8) {
                                        accountFeedback = false to "Kata sandi baru minimal 8 karakter."
                                        return@Button
                                    }
                                    if (newPasswordInput.isNotEmpty() && newPasswordInput != confirmNewPasswordInput) {
                                        accountFeedback = false to "Konfirmasi kata sandi baru tidak cocok."
                                        return@Button
                                    }
                                    accountFeedback = null
                                    isSavingAccount = true
                                    scope.launch {
                                        val res = repository.updateAccountCredentials(
                                            currentPassword = currentPasswordInput,
                                            newEmail = editEmail,
                                            newPassword = newPasswordInput,
                                            newName = editName
                                        )
                                        isSavingAccount = false
                                        res.onSuccess {
                                            currentPasswordInput = ""
                                            newPasswordInput = ""
                                            confirmNewPasswordInput = ""
                                            accountFeedback = true to "Email / kata sandi berhasil diperbarui."
                                        }.onFailure { err ->
                                            accountFeedback = false to (err.message ?: "Gagal memperbarui akun.")
                                        }
                                    }
                                },
                                enabled = !isSavingAccount,
                                colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                if (isSavingAccount) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("Simpan Perubahan Akun", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Masuk ke Server PocketBase",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = GateColors.InkPrimary
                    )
                    Text(
                        text = "Sinkronisasi otomatis foto & data gerbang ke Papan Planner secara langsung.",
                        fontSize = 13.sp,
                        color = GateColors.InkSecondary
                    )

                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage!!,
                            color = GateColors.DangerText,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(GateColors.DangerBg, RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        )
                    }

                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("URL Server PocketBase") },
                        placeholder = { Text("https://gate.rilah.site") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                    )

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email Petugas") },
                        placeholder = { Text("officer@gate.rilah.site") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Kata Sandi") },
                        singleLine = true,
                        visualTransformation = if (showPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) {
                                        Icons.Default.VisibilityOff
                                    } else {
                                        Icons.Default.Visibility
                                    },
                                    contentDescription = if (showPassword) {
                                        "Sembunyikan kata sandi"
                                    } else {
                                        "Tampilkan kata sandi"
                                    }
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )

                    Button(
                        onClick = {
                            if (serverUrl.isBlank() || email.isBlank() || password.isBlank()) {
                                errorMessage = "URL server, email, dan kata sandi wajib diisi."
                                return@Button
                            }
                            errorMessage = null
                            isLoading = true
                            scope.launch {
                                val res = repository.login(serverUrl, email, password)
                                isLoading = false
                                res.onSuccess {
                                    password = ""
                                    onAuthenticated()
                                }.onFailure { err ->
                                    errorMessage = err.message ?: "Gagal masuk ke server."
                                }
                            }
                        },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Masuk", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Mode Offline Saja",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = GateColors.InkPrimary
                    )
                    Text(
                        text = "Gunakan kamera, OCR offline, penyimpanan lokal, export CSV, dan kirim WhatsApp tanpa login server terlebih dahulu.",
                        fontSize = 13.sp,
                        color = GateColors.InkSecondary
                    )
                    OutlinedTextField(
                        value = offlineOfficerName,
                        onValueChange = { offlineOfficerName = it },
                        label = { Text("Nama Petugas di Laporan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    HorizontalDivider(color = GateColors.BorderSlate)
                    OutlinedButton(
                        onClick = {
                            repository.enableOfflineMode(offlineOfficerName, serverUrl)
                            onAuthenticated()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Lanjut Mode Offline Saja", fontWeight = FontWeight.SemiBold)
                    }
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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = GateColors.HarborNavy
                        )
                        Column {
                            Text(
                                text = "Pembaruan Aplikasi",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = GateColors.InkPrimary
                            )
                            Text(
                                text = "Terpasang: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = GateColors.InkSecondary
                            )
                        }
                    }

                    if (!updateStatusText.isNullOrBlank()) {
                        val isPositive = updateInfo?.isUpdateAvailable == true
                        Text(
                            text = updateStatusText!!,
                            fontSize = 13.sp,
                            color = if (isPositive) GateColors.EmeraldText else GateColors.InkSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isPositive) GateColors.EmeraldBg else GateColors.PaperBg,
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(10.dp)
                        )
                    }

                    if (isDownloadingUpdate) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = { downloadProgress },
                                modifier = Modifier.fillMaxWidth(),
                                color = GateColors.CargoOrange
                            )
                            Text(
                                text = "Mengunduh pembaruan... ${(downloadProgress * 100).toInt()}%",
                                fontSize = 12.sp,
                                color = GateColors.InkSecondary
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                isCheckingUpdate = true
                                updateStatusText = null
                                scope.launch {
                                    val res = appUpdateManager.checkLatestRelease()
                                    isCheckingUpdate = false
                                    res.onSuccess { info ->
                                        updateInfo = info
                                        updateStatusText = when {
                                            info == null -> "Belum ada rilis APK tersedia di GitHub."
                                            info.isUpdateAvailable -> "Versi baru ${info.tagName} tersedia (${String.format("%.1f", info.apkSizeBytes / (1024f * 1024f))} MB)."
                                            else -> "Aplikasi sudah versi terbaru (${info.tagName})."
                                        }
                                    }.onFailure { err ->
                                        updateStatusText = err.message ?: "Gagal memeriksa pembaruan."
                                    }
                                }
                            },
                            enabled = !isCheckingUpdate && !isDownloadingUpdate,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = if (isCheckingUpdate) "Memeriksa..." else "Cek Pembaruan",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }

                        val available = updateInfo?.takeIf { it.isUpdateAvailable }
                        if (available != null) {
                            Button(
                                onClick = {
                                    val readyApk = downloadedApkFile?.takeIf { it.exists() }
                                    if (readyApk != null) {
                                        val launchRes = appUpdateManager.installApk(readyApk)
                                        if (launchRes == InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION) {
                                            updateStatusText = "Aktifkan izin 'Izinkan dari sumber ini' di pengaturan, lalu tekan Pasang APK kembali."
                                        }
                                    } else {
                                        isDownloadingUpdate = true
                                        downloadProgress = 0f
                                        scope.launch {
                                            val dlRes = appUpdateManager.downloadApk(available) { pct ->
                                                downloadProgress = pct
                                            }
                                            isDownloadingUpdate = false
                                            dlRes.onSuccess { file ->
                                                downloadedApkFile = file
                                                val launchRes = appUpdateManager.installApk(file)
                                                if (launchRes == InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION) {
                                                    updateStatusText = "Unduhan selesai. Aktifkan izin instalasi aplikasi ini di pengaturan, lalu tekan Pasang APK."
                                                } else {
                                                    updateStatusText = "Installer Android dibuka untuk memperbarui aplikasi."
                                                }
                                            }.onFailure { err ->
                                                updateStatusText = err.message ?: "Gagal mengunduh file update."
                                            }
                                        }
                                    }
                                },
                                enabled = !isDownloadingUpdate,
                                colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .height(46.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = if (downloadedApkFile?.exists() == true) "Pasang APK" else "Update Sekarang",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
