package com.containergate.ocr.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object GateColors {
    val HarborNavy = Color(0xFF0F2942)
    val HarborNavyLight = Color(0xFF1F4E78)
    val CargoOrange = Color(0xFFC2410C)
    val CargoOrangeDark = Color(0xFF9A3412)
    val PaperBg = Color(0xFFF4F5F7)
    val CardSurface = Color(0xFFFFFFFF)
    val BorderSlate = Color(0xFFE2E8F0)
    val InkPrimary = Color(0xFF0F172A)
    val InkSecondary = Color(0xFF475569)

    val EmeraldBg = Color(0xFFECFDF5)
    val EmeraldText = Color(0xFF047857)
    val CobaltBg = Color(0xFFEFF6FF)
    val CobaltText = Color(0xFF1D4ED8)
    val AmberBg = Color(0xFFFFFBEB)
    val AmberText = Color(0xFFB45309)
    val DangerBg = Color(0xFFFEF2F2)
    val DangerText = Color(0xFFB91C1C)
}

private val LightColors = lightColorScheme(
    primary = GateColors.HarborNavy,
    onPrimary = Color.White,
    secondary = GateColors.CargoOrange,
    onSecondary = Color.White,
    background = GateColors.PaperBg,
    onBackground = GateColors.InkPrimary,
    surface = GateColors.CardSurface,
    onSurface = GateColors.InkPrimary,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = GateColors.InkSecondary,
    outline = GateColors.BorderSlate,
    error = GateColors.DangerText,
    onError = Color.White
)

@Composable
fun ContainerGateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content
    )
}
