package com.containergate.ocr

import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.containergate.ocr.ui.CameraCaptureScreen
import com.containergate.ocr.ui.ConfirmTransactionInput
import com.containergate.ocr.ui.ConfirmTransactionScreen
import com.containergate.ocr.ui.DashboardScreen
import com.containergate.ocr.ui.ServerSettingsScreen
import com.containergate.ocr.ui.theme.ContainerGateTheme
import kotlinx.coroutines.launch

private sealed interface AppScreen {
    data object Settings : AppScreen
    data object Dashboard : AppScreen
    data class Camera(val initialDirection: String) : AppScreen
    data class Confirm(val input: ConfirmTransactionInput) : AppScreen
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        val container = (application as ContainerGateApp).container

        setContent {
            ContainerGateTheme {
                val session by container.repository.sessionFlow.collectAsState()
                val loginAlert by container.repository.loginAlertFlow.collectAsState()
                val scope = rememberCoroutineScope()

                var currentScreen by remember {
                    mutableStateOf<AppScreen>(
                        if (session.isConfigured) AppScreen.Dashboard else AppScreen.Settings
                    )
                }
                var lastBackPressMillis by remember { mutableLongStateOf(0L) }

                LaunchedEffect(loginAlert?.wasKicked) {
                    if (loginAlert?.wasKicked == true) {
                        currentScreen = AppScreen.Settings
                    }
                }

                BackHandler(enabled = currentScreen !is AppScreen.Camera) {
                    when (currentScreen) {
                        is AppScreen.Confirm -> {
                            currentScreen = AppScreen.Dashboard
                        }

                        AppScreen.Settings -> {
                            if (session.isConfigured) {
                                currentScreen = AppScreen.Dashboard
                            } else {
                                val now = System.currentTimeMillis()
                                if (now - lastBackPressMillis < 2000L) {
                                    moveTaskToBack(true)
                                } else {
                                    lastBackPressMillis = now
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Tekan kembali sekali lagi untuk keluar",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }

                        AppScreen.Dashboard -> {
                            val now = System.currentTimeMillis()
                            if (now - lastBackPressMillis < 2000L) {
                                moveTaskToBack(true)
                            } else {
                                lastBackPressMillis = now
                                Toast.makeText(
                                    this@MainActivity,
                                    "Tekan kembali sekali lagi untuk keluar",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }

                        is AppScreen.Camera -> Unit
                    }
                }

                when (val screen = currentScreen) {
                    AppScreen.Settings -> {
                        ServerSettingsScreen(
                            session = session,
                            repository = container.repository,
                            appUpdateManager = container.appUpdateManager,
                            canNavigateBack = session.isConfigured,
                            onAuthenticated = { currentScreen = AppScreen.Dashboard },
                            onBack = { currentScreen = AppScreen.Dashboard }
                        )
                    }

                    AppScreen.Dashboard -> {
                        DashboardScreen(
                            session = session,
                            repository = container.repository,
                            whatsAppShareHelper = container.whatsAppShareHelper,
                            shiftExportManager = container.shiftExportManager,
                            appUpdateManager = container.appUpdateManager,
                            onStartScan = { dir ->
                                if (!session.isGuest) {
                                    currentScreen = AppScreen.Camera(dir)
                                }
                            },
                            onEditTransaction = { txId ->
                                if (!session.isGuest) {
                                    scope.launch {
                                        val existing = container.repository.getTransaction(txId)
                                        if (existing != null) {
                                            currentScreen = AppScreen.Confirm(
                                                ConfirmTransactionInput(existingTx = existing)
                                            )
                                        }
                                    }
                                }
                            },
                            onOpenSettings = { currentScreen = AppScreen.Settings }
                        )
                    }

                    is AppScreen.Camera -> {
                        CameraCaptureScreen(
                            initialDirection = screen.initialDirection,
                            repository = container.repository,
                            photoStorage = container.photoStorage,
                            ocrProcessor = container.ocrProcessor,
                            onCancel = { currentScreen = AppScreen.Dashboard },
                            onCaptureComplete = { bundle ->
                                currentScreen = AppScreen.Confirm(
                                    ConfirmTransactionInput(
                                        captureBundle = bundle,
                                        initialDirection = screen.initialDirection
                                    )
                                )
                            }
                        )
                    }

                    is AppScreen.Confirm -> {
                        ConfirmTransactionScreen(
                            input = screen.input,
                            repository = container.repository,
                            photoStorage = container.photoStorage,
                            ocrProcessor = container.ocrProcessor,
                            whatsAppShareHelper = container.whatsAppShareHelper,
                            onCancel = { currentScreen = AppScreen.Dashboard },
                            onSaved = { currentScreen = AppScreen.Dashboard }
                        )
                    }
                }

                val kickedAlert = loginAlert?.takeIf { it.wasKicked }
                if (kickedAlert != null) {
                    AlertDialog(
                        onDismissRequest = { container.repository.dismissLoginAlert() },
                        title = { Text("Masuk di Perangkat Lain") },
                        text = { Text(kickedAlert.message) },
                        confirmButton = {
                            Button(onClick = { container.repository.dismissLoginAlert() }) {
                                Text("Mengerti")
                            }
                        }
                    )
                }
            }
        }
    }
}
