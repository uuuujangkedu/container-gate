package com.containergate.ocr.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.containergate.ocr.data.local.UserSessionState
import com.containergate.ocr.data.repository.GateRepository
import com.containergate.ocr.ui.theme.GateColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerSettingsScreen(
    session: UserSessionState,
    repository: GateRepository,
    canNavigateBack: Boolean,
    onAuthenticated: () -> Unit,
    onBack: () -> Unit
) {
    var serverUrl by remember(session.serverUrl) { mutableStateOf(session.serverUrl) }
    var email by remember(session.userEmail) { mutableStateOf(session.userEmail) }
    var password by remember { mutableStateOf("") }
    var offlineOfficerName by remember(session.officerName) {
        mutableStateOf(session.officerName.ifBlank { "Petugas Gerbang" })
    }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = GateColors.PaperBg,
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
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
                                    repository.logout()
                                },
                                border = BorderStroke(1.dp, GateColors.DangerText),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = GateColors.DangerText)
                            ) {
                                Text("Keluar Akun")
                            }
                            if (canNavigateBack) {
                                Button(
                                    onClick = onBack,
                                    colors = ButtonDefaults.buttonColors(containerColor = GateColors.HarborNavy)
                                ) {
                                    Text("Ke Dashboard")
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
                        visualTransformation = PasswordVisualTransformation(),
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
        }
    }
}
