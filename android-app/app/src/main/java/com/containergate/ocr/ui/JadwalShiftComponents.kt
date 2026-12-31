package com.containergate.ocr.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.containergate.ocr.data.local.ShiftSessionEntity
import com.containergate.ocr.data.local.ShiftType
import com.containergate.ocr.data.remote.JadwalEntry
import com.containergate.ocr.data.remote.JadwalShiftResponse
import com.containergate.ocr.ui.theme.GateColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun JadwalSummaryCard(
    jadwal: JadwalShiftResponse,
    activeShift: ShiftSessionEntity?,
    onApplyShift: (String, String) -> Unit,
    onOpenDialog: () -> Unit
) {
    val primaryEntry = jadwal.activeEntry ?: jadwal.todayEntry
    val nextEntry = remember(jadwal) {
        val pivot = primaryEntry?.tanggal ?: jadwal.today
        jadwal.myWeek.firstOrNull { it.tanggal > pivot }
    }
    val canApplyShift = primaryEntry != null &&
        (primaryEntry.shiftType == ShiftType.PAGI || primaryEntry.shiftType == ShiftType.MALAM) &&
        activeShift != null &&
        (activeShift.shiftDate != primaryEntry.tanggal || activeShift.shiftType != primaryEntry.shiftType)

    Card(
        colors = CardDefaults.cardColors(containerColor = GateColors.CardSurface),
        border = BorderStroke(1.dp, GateColors.BorderSlate),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.clickable { onOpenDialog() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = GateColors.HarborNavy,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Jadwal ${jadwal.matchedName}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = GateColors.InkPrimary
                    )
                    Text(
                        text = "jadwalbsi.rilah.site",
                        fontSize = 11.sp,
                        color = GateColors.InkSecondary
                    )
                }

                TextButton(
                    onClick = onOpenDialog,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Mingguan",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (primaryEntry != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = formatShortDateId(primaryEntry.tanggal),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = GateColors.InkPrimary
                            )
                            JadwalShiftBadge(entry = primaryEntry)
                        }
                    } else {
                        Text(
                            text = "Jadwal hari ini belum tersedia",
                            fontSize = 12.sp,
                            color = GateColors.InkSecondary
                        )
                    }

                    if (nextEntry != null) {
                        Text(
                            text = "Berikutnya (${formatShortDateId(nextEntry.tanggal)}): ${nextEntry.label}",
                            fontSize = 11.sp,
                            color = GateColors.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (canApplyShift && primaryEntry != null) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onApplyShift(primaryEntry.tanggal, primaryEntry.shiftType) },
                        colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Pakai Shift", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun JadwalShiftDialog(
    initialJadwal: JadwalShiftResponse?,
    activeShift: ShiftSessionEntity?,
    onFetchWeek: suspend (weekOffset: Int, forceRefresh: Boolean) -> Result<JadwalShiftResponse>,
    onSelectShift: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var weekOffset by remember { mutableIntStateOf(initialJadwal?.weekOffset ?: 0) }
    var jadwal by remember { mutableStateOf(initialJadwal) }
    var isLoading by remember { mutableStateOf(initialJadwal == null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showAllOfficers by remember { mutableStateOf(false) }

    fun loadWeek(targetOffset: Int, forceRefresh: Boolean = false) {
        weekOffset = targetOffset.coerceIn(-4, 4)
        isLoading = true
        errorMsg = null
        scope.launch {
            onFetchWeek(weekOffset, forceRefresh).fold(
                onSuccess = { data ->
                    jadwal = data
                    isLoading = false
                },
                onFailure = { err ->
                    errorMsg = err.message ?: "Gagal memuat jadwal dari jadwalbsi.rilah.site"
                    isLoading = false
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        if (initialJadwal == null) {
            loadWeek(0, forceRefresh = false)
        }
    }

    val matchedName = jadwal?.matchedName ?: "Rizki"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Jadwal Shift $matchedName",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = GateColors.InkPrimary
                    )
                    Text(
                        text = "Sumber: jadwalbsi.rilah.site",
                        fontSize = 11.sp,
                        color = GateColors.InkSecondary
                    )
                }
                IconButton(
                    onClick = { loadWeek(weekOffset, forceRefresh = true) },
                    enabled = !isLoading
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Muat ulang jadwal",
                        tint = GateColors.HarborNavy
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Week navigation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { loadWeek(weekOffset - 1) },
                        enabled = !isLoading && weekOffset > -4
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Minggu sebelumnya"
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = !isLoading && weekOffset != 0) { loadWeek(0) }
                    ) {
                        val rangeLabel = if (!jadwal?.weekStart.isNullOrBlank() && !jadwal?.weekEnd.isNullOrBlank()) {
                            "${formatShortDateId(jadwal!!.weekStart, includeDay = false)} - ${formatShortDateId(jadwal!!.weekEnd, includeDay = false)}"
                        } else {
                            when {
                                weekOffset == 0 -> "Minggu Ini"
                                weekOffset > 0 -> "+$weekOffset Minggu"
                                else -> "$weekOffset Minggu"
                            }
                        }
                        Text(
                            text = rangeLabel,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = GateColors.InkPrimary
                        )
                        if (weekOffset != 0) {
                            Text(
                                text = "Ketuk untuk kembali ke minggu ini",
                                fontSize = 10.sp,
                                color = GateColors.CargoOrange
                            )
                        }
                    }

                    IconButton(
                        onClick = { loadWeek(weekOffset + 1) },
                        enabled = !isLoading && weekOffset < 4
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Minggu berikutnya"
                        )
                    }
                }

                // Filter toggle: Rizki vs Semua Petugas
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showAllOfficers = false },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (!showAllOfficers) GateColors.HarborNavy else GateColors.PaperBg,
                            contentColor = if (!showAllOfficers) Color.White else GateColors.InkPrimary
                        )
                    ) {
                        Text(matchedName, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { showAllOfficers = true },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (showAllOfficers) GateColors.HarborNavy else GateColors.PaperBg,
                            contentColor = if (showAllOfficers) Color.White else GateColors.InkPrimary
                        )
                    ) {
                        Text("Semua Petugas", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = GateColors.CargoOrange,
                                    strokeWidth = 3.dp
                                )
                                Text("Memuat jadwal...", fontSize = 12.sp, color = GateColors.InkSecondary)
                            }
                        }
                    }

                    errorMsg != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = errorMsg!!,
                                fontSize = 12.sp,
                                color = GateColors.DangerText
                            )
                            OutlinedButton(onClick = { loadWeek(weekOffset, forceRefresh = true) }) {
                                Text("Coba Lagi", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    jadwal != null -> {
                        val data = jadwal!!
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 340.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!showAllOfficers) {
                                if (data.myWeek.isEmpty()) {
                                    Text(
                                        text = "Tidak ada data jadwal untuk $matchedName pada minggu ini.",
                                        fontSize = 12.sp,
                                        color = GateColors.InkSecondary,
                                        modifier = Modifier.padding(vertical = 12.dp)
                                    )
                                } else {
                                    Text(
                                        text = "Ketuk hari PAGI atau MALAM untuk langsung membuka shift tersebut.",
                                        fontSize = 11.sp,
                                        color = GateColors.InkSecondary
                                    )
                                    data.myWeek.forEach { entry ->
                                        val isToday = entry.tanggal == data.today
                                        val isActiveOpen = activeShift != null &&
                                            activeShift.shiftDate == entry.tanggal &&
                                            activeShift.shiftType == entry.shiftType
                                        val isWorkingShift = entry.shiftType == ShiftType.PAGI || entry.shiftType == ShiftType.MALAM
                                        Card(
                                            colors = CardDefaults.cardColors(
                                                containerColor = when {
                                                    isActiveOpen -> Color(0xFFF0F5FA)
                                                    isToday -> Color(0xFFFFFBF5)
                                                    else -> GateColors.CardSurface
                                                }
                                            ),
                                            border = BorderStroke(
                                                width = if (isToday || isActiveOpen) 1.5.dp else 1.dp,
                                                color = when {
                                                    isActiveOpen -> GateColors.HarborNavy
                                                    isToday -> GateColors.CargoOrange
                                                    else -> GateColors.BorderSlate
                                                }
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(
                                                    if (isWorkingShift) {
                                                        Modifier.clickable {
                                                            onSelectShift(entry.tanggal, entry.shiftType)
                                                        }
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = formatShortDateId(entry.tanggal),
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 13.sp,
                                                            color = GateColors.InkPrimary
                                                        )
                                                        if (isToday) {
                                                            MiniTag("Hari ini", GateColors.AmberBg, GateColors.AmberText)
                                                        }
                                                        if (isActiveOpen) {
                                                            MiniTag("Aktif", GateColors.CobaltBg, GateColors.CobaltText)
                                                        }
                                                    }
                                                    Text(
                                                        text = entry.tanggal,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 11.sp,
                                                        color = GateColors.InkSecondary
                                                    )
                                                }
                                                JadwalShiftBadge(entry = entry)
                                            }
                                        }
                                    }
                                }
                            } else {
                                val byDate = data.allWeek.groupBy { it.tanggal }.toSortedMap()
                                if (byDate.isEmpty()) {
                                    Text(
                                        text = "Belum ada data jadwal minggu ini.",
                                        fontSize = 12.sp,
                                        color = GateColors.InkSecondary,
                                        modifier = Modifier.padding(vertical = 12.dp)
                                    )
                                } else {
                                    byDate.forEach { (date, entries) ->
                                        val isToday = date == data.today
                                        val pagiNames = entries.filter { it.shiftType == ShiftType.PAGI }.map { it.nama }
                                        val malamNames = entries.filter { it.shiftType == ShiftType.MALAM }.map { it.nama }
                                        Card(
                                            colors = CardDefaults.cardColors(
                                                containerColor = if (isToday) Color(0xFFFFFBF5) else GateColors.CardSurface
                                            ),
                                            border = BorderStroke(
                                                width = if (isToday) 1.5.dp else 1.dp,
                                                color = if (isToday) GateColors.CargoOrange else GateColors.BorderSlate
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = formatShortDateId(date),
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = GateColors.InkPrimary
                                                    )
                                                    if (isToday) {
                                                        MiniTag("Hari ini", GateColors.AmberBg, GateColors.AmberText)
                                                    }
                                                }
                                                HorizontalDivider(color = GateColors.BorderSlate)
                                                Text(
                                                    text = "Pagi: ${pagiNames.joinToString(", ").ifBlank { "-" }}",
                                                    fontSize = 11.sp,
                                                    color = GateColors.EmeraldText,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    text = "Malam: ${malamNames.joinToString(", ").ifBlank { "-" }}",
                                                    fontSize = 11.sp,
                                                    color = GateColors.HarborNavy,
                                                    fontWeight = FontWeight.Medium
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun JadwalShiftBadge(entry: JadwalEntry) {
    val (bg, fg, text) = when (entry.shiftType) {
        ShiftType.PAGI -> Triple(GateColors.EmeraldBg, GateColors.EmeraldText, "PAGI 08-20")
        ShiftType.MALAM -> Triple(GateColors.CobaltBg, GateColors.HarborNavy, "MALAM 20-08")
        else -> Triple(GateColors.PaperBg, GateColors.InkSecondary, "OFF / Libur")
    }
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun MiniTag(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(5.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun formatShortDateId(ymd: String, includeDay: Boolean = true): String {
    val parsed = runCatching {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(ymd)
    }.getOrNull() ?: return ymd
    val cal = Calendar.getInstance().apply { time = parsed }
    val days = arrayOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab")
    val months = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
    val dayName = days[cal.get(Calendar.DAY_OF_WEEK) - 1]
    val dayNum = cal.get(Calendar.DAY_OF_MONTH)
    val monthName = months[cal.get(Calendar.MONTH)]
    return if (includeDay) "$dayName, $dayNum $monthName" else "$dayNum $monthName"
}
