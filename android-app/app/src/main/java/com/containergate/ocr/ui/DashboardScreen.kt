package com.containergate.ocr.ui

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.containergate.ocr.data.DuplicateDetector
import com.containergate.ocr.data.local.ContainerSize
import com.containergate.ocr.data.local.DirectionType
import com.containergate.ocr.data.local.LoadStatus
import com.containergate.ocr.data.local.ShiftSessionEntity
import com.containergate.ocr.data.local.ShiftType
import com.containergate.ocr.data.local.SyncStatus
import com.containergate.ocr.data.local.TransactionWithContainers
import com.containergate.ocr.data.local.UserSessionState
import com.containergate.ocr.data.remote.JadwalShiftResponse
import com.containergate.ocr.data.remote.RealtimeStatus
import com.containergate.ocr.data.remote.SyncApiService
import com.containergate.ocr.data.repository.GateRepository
import com.containergate.ocr.export.ExportDirectionFilter
import com.containergate.ocr.export.ExportFormat
import com.containergate.ocr.export.ShiftExportManager
import com.containergate.ocr.media.WhatsAppShareHelper
import com.containergate.ocr.shift.ShiftScanDecision
import com.containergate.ocr.shift.ShiftScanGuard
import com.containergate.ocr.shift.ShiftScanReason
import com.containergate.ocr.ui.theme.GateColors
import com.containergate.ocr.update.AppReleaseInfo
import com.containergate.ocr.update.AppUpdateManager
import com.containergate.ocr.update.InstallLaunchResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar
import java.util.Locale

private enum class DashboardFilter(val label: String) {
    ALL("Semua"),
    IN("Masuk (IN)"),
    OUT("Keluar (OUT)"),
    DUPLICATES("Duplikat"),
    UNSHARED_WA("Belum WA"),
    UNSYNCED("Belum Sync")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DashboardScreen(
    session: UserSessionState,
    repository: GateRepository,
    whatsAppShareHelper: WhatsAppShareHelper,
    shiftExportManager: ShiftExportManager,
    appUpdateManager: AppUpdateManager,
    onStartScan: (String) -> Unit,
    onEditTransaction: (Long) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val activeShift by repository.observeActiveShift().collectAsState(initial = null)
    val pendingSyncCount by repository.observePendingSyncCount().collectAsState(initial = 0)
    val realtimeStatus by repository.realtimeStatus.collectAsState()
    val sessionExpired by repository.sessionExpiredFlow.collectAsState()
    val loginAlert by repository.loginAlertFlow.collectAsState()
    val isGuest = session.isGuest
    val isKeyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    var availableUpdate by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableFloatStateOf(0f) }
    var downloadedUpdateApk by remember { mutableStateOf<File?>(null) }
    var lastUpdateCheckMillis by remember { mutableLongStateOf(0L) }
    var jadwalInfo by remember { mutableStateOf<JadwalShiftResponse?>(null) }
    var showJadwalDialog by remember { mutableStateOf(false) }
    var clockTickMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showScanLockedDialog by remember { mutableStateOf(false) }
    var isRefreshingJadwalLock by remember { mutableStateOf(false) }
    var userManuallyBrowsedShift by remember { mutableStateOf(false) }
    var pendingShiftMismatchDirection by remember { mutableStateOf<String?>(null) }

    val scanDecision = remember(session, jadwalInfo, clockTickMillis) {
        ShiftScanGuard.evaluate(session, jadwalInfo, clockTickMillis)
    }
    val isReadOnlyMode = isGuest || !scanDecision.canScan

    fun checkAutoShiftRollover() {
        scope.launch {
            val switched = repository.autoSwitchShiftIfRolloverDue(userManuallyBrowsedShift)
            if (switched != null) {
                Toast.makeText(
                    context,
                    "Shift otomatis beralih ke ${GateRepository.shiftLabel(switched.shiftType)} (${switched.shiftDate}).",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun handleScanRequest(direction: String) {
        val now = System.currentTimeMillis()
        clockTickMillis = now
        val latestDecision = ShiftScanGuard.evaluate(session, jadwalInfo, now)
        if (!latestDecision.canScan) {
            showScanLockedDialog = true
            return
        }
        val current = activeShift
        val expectedDate = GateRepository.defaultShiftDate(now)
        val expectedType = GateRepository.defaultShiftType(now)
        if (current != null && (current.shiftDate != expectedDate || current.shiftType != expectedType)) {
            pendingShiftMismatchDirection = direction
        } else {
            onStartScan(direction)
        }
    }

    fun refreshJadwal(forceRefresh: Boolean = false, showUserFeedback: Boolean = false) {
        if (!session.isAuthenticated) {
            jadwalInfo = null
            if (showUserFeedback) {
                Toast.makeText(context, "Masuk akun terlebih dahulu untuk mengecek jadwal.", Toast.LENGTH_SHORT).show()
            }
            return
        }
        if (isRefreshingJadwalLock && showUserFeedback) return
        scope.launch {
            isRefreshingJadwalLock = true
            try {
                if (showUserFeedback) {
                    repository.refreshSessionIfNeeded(force = true)
                }
                val res = repository.fetchJadwalShift(weekOffset = 0, forceRefresh = forceRefresh)
                res.onSuccess { data ->
                    jadwalInfo = data
                    val now = System.currentTimeMillis()
                    clockTickMillis = now
                    repository.autoAlignShiftFromJadwal(data)
                    if (showUserFeedback) {
                        val latestSession = repository.sessionFlow.value
                        val updated = ShiftScanGuard.evaluate(latestSession, data, now)
                        val msg = if (updated.canScan) {
                            "Jadwal diperbarui! Akun Anda sekarang aktif di shift ini."
                        } else {
                            val officers = updated.scheduledOfficers.joinToString(", ").ifBlank { "-" }
                            "Jadwal diperbarui. Shift ${updated.currentShiftType} masih untuk: $officers."
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                }.onFailure { err ->
                    if (showUserFeedback) {
                        Toast.makeText(
                            context,
                            err.message ?: "Gagal memeriksa jadwal dari jadwalbsi.rilah.site.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } finally {
                isRefreshingJadwalLock = false
            }
        }
    }

    fun refreshUpdateBanner(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastUpdateCheckMillis < 45_000L) return
        lastUpdateCheckMillis = now
        scope.launch {
            appUpdateManager.checkLatestRelease().onSuccess { info ->
                if (info?.isUpdateAvailable == true) {
                    if (availableUpdate?.tagName != info.tagName) {
                        downloadedUpdateApk = null
                    }
                    availableUpdate = info
                } else if (info != null && !info.isUpdateAvailable) {
                    availableUpdate = null
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        repository.ensureActiveShift()
        checkAutoShiftRollover()
        repository.refreshSessionIfNeeded(force = false)
        repository.runDailyPhotoCleanupIfNeeded()
        refreshUpdateBanner(force = true)
        refreshJadwal(forceRefresh = false)
    }

    // Lifecycle-aware PocketBase SSE Realtime + live update check on foreground resume
    DisposableEffect(lifecycleOwner, session.isAuthenticated, session.normalizedServerUrl) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    checkAutoShiftRollover()
                    if (session.isAuthenticated) {
                        scope.launch {
                            repository.refreshSessionIfNeeded(force = false)
                        }
                        repository.startRealtime()
                        if (!session.isGuest) {
                            repository.triggerSyncNow()
                        }
                        repository.schedulePull(delayMs = 50L)
                        refreshJadwal(forceRefresh = false)
                    } else {
                        repository.stopRealtime()
                    }
                    refreshUpdateBanner(force = false)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    repository.stopRealtime()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            if (session.isAuthenticated) {
                repository.startRealtime()
                repository.schedulePull(delayMs = 50L)
            } else {
                repository.stopRealtime()
            }
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            repository.stopRealtime()
        }
    }

    // Periodic ETag-cached release check every 90s while Dashboard stays open in foreground
    LaunchedEffect(lifecycleOwner) {
        while (isActive) {
            delay(90_000L)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                refreshUpdateBanner(force = true)
            }
        }
    }

    // Re-evaluate shift / grace-period boundaries & auto shift rollover every 30s while Dashboard is open
    LaunchedEffect(lifecycleOwner) {
        while (isActive) {
            delay(30_000L)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                clockTickMillis = System.currentTimeMillis()
                checkAutoShiftRollover()
            }
        }
    }

    val transactionsFlow = remember(activeShift?.id) {
        activeShift?.let { repository.observeTransactionsForShift(it.id) } ?: flowOf(emptyList())
    }
    val transactions by transactionsFlow.collectAsState(initial = emptyList())

    var searchQuery by remember { mutableStateOf("") }
    var isNavbarSearchActive by remember { mutableStateOf(false) }
    val navbarSearchFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 2 }
    }
    var selectedFilter by remember { mutableStateOf(DashboardFilter.ALL) }

    LaunchedEffect(isNavbarSearchActive) {
        if (isNavbarSearchActive) {
            runCatching { navbarSearchFocusRequester.requestFocus() }
        }
    }

    BackHandler(enabled = isNavbarSearchActive) {
        isNavbarSearchActive = false
    }
    var showShiftDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var zoomPhoto by remember { mutableStateOf<ZoomPhotoRequest?>(null) }
    var pendingDeleteTx by remember { mutableStateOf<TransactionWithContainers?>(null) }
    var isDeletingTx by remember { mutableStateOf(false) }
    var pendingUndoDeleteTx by remember { mutableStateOf<TransactionWithContainers?>(null) }
    var undoDeleteJob by remember { mutableStateOf<Job?>(null) }

    fun finalizePendingDeleteNow(target: TransactionWithContainers) {
        scope.launch {
            val plate = target.transaction.licensePlate
            val remoteOk = repository.deleteTransaction(target.transaction.id)
            if (!remoteOk) {
                Toast.makeText(
                    context,
                    "$plate dihapus di HP (offline). Hapus di Web Board jika masih tampil.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun scheduleUndoableDelete(target: TransactionWithContainers) {
        // Commit any previous pending delete immediately before staging the new one
        pendingUndoDeleteTx?.let { prev ->
            undoDeleteJob?.cancel()
            finalizePendingDeleteNow(prev)
        }
        pendingUndoDeleteTx = target
        undoDeleteJob = scope.launch {
            delay(6_000L)
            val toCommit = pendingUndoDeleteTx
            if (toCommit?.transaction?.id == target.transaction.id) {
                pendingUndoDeleteTx = null
                finalizePendingDeleteNow(toCommit)
            }
        }
    }

    fun undoPendingDelete() {
        val restored = pendingUndoDeleteTx ?: return
        undoDeleteJob?.cancel()
        undoDeleteJob = null
        pendingUndoDeleteTx = null
        Toast.makeText(
            context,
            "Penghapusan ${restored.transaction.licensePlate} dibatalkan.",
            Toast.LENGTH_SHORT
        ).show()
    }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedTxIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var isPreparingWaShare by remember { mutableStateOf(false) }
    var waBatchChoiceItems by remember { mutableStateOf<List<TransactionWithContainers>>(emptyList()) }
    var waSeparateQueue by remember { mutableStateOf<List<TransactionWithContainers>>(emptyList()) }
    var waQueueIndex by remember { mutableIntStateOf(0) }

    fun launchSingleWaShare(item: TransactionWithContainers, onAfterLaunch: () -> Unit = {}) {
        if (isPreparingWaShare) return
        isPreparingWaShare = true
        scope.launch {
            try {
                whatsAppShareHelper.shareTransaction(item)
                repository.setTransactionsWaShared(listOf(item.transaction.id), true)
            } finally {
                isPreparingWaShare = false
                onAfterLaunch()
            }
        }
    }

    fun launchCombinedWaShare(items: List<TransactionWithContainers>) {
        if (isPreparingWaShare || items.isEmpty()) return
        isPreparingWaShare = true
        scope.launch {
            try {
                whatsAppShareHelper.shareBatchTransactions(items)
                repository.setTransactionsWaShared(items.map { it.transaction.id }, true)
            } finally {
                isPreparingWaShare = false
            }
        }
    }

    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedTxIds = emptySet()
    }

    LaunchedEffect(isReadOnlyMode) {
        if (isReadOnlyMode && isSelectionMode) {
            isSelectionMode = false
            selectedTxIds = emptySet()
        }
    }

    fun toggleTxSelection(txId: Long) {
        selectedTxIds = if (txId in selectedTxIds) {
            selectedTxIds - txId
        } else {
            selectedTxIds + txId
        }
    }

    val duplicateTxIds = remember(transactions) {
        DuplicateDetector.findDuplicateTransactionIds(transactions)
    }

    val filteredTransactions = remember(transactions, searchQuery, selectedFilter, pendingUndoDeleteTx, duplicateTxIds) {
        val hiddenDeleteId = pendingUndoDeleteTx?.transaction?.id
        val q = searchQuery.trim().lowercase()
        transactions.filter { item ->
            val tx = item.transaction
            if (hiddenDeleteId != null && tx.id == hiddenDeleteId) return@filter false
            val filterMatch = when (selectedFilter) {
                DashboardFilter.ALL -> true
                DashboardFilter.IN -> tx.direction == DirectionType.IN
                DashboardFilter.OUT -> tx.direction == DirectionType.OUT
                DashboardFilter.DUPLICATES -> tx.id in duplicateTxIds
                DashboardFilter.UNSHARED_WA -> !tx.isSharedToWa
                DashboardFilter.UNSYNCED -> tx.syncStatus != SyncStatus.SYNCED
            }
            if (!filterMatch) return@filter false
            if (q.isEmpty()) return@filter true
            tx.licensePlate.lowercase().contains(q) ||
                item.containers.any {
                    it.containerNumber.lowercase().contains(q) ||
                        it.containerType.lowercase().contains(q) ||
                        (it.isoCode?.lowercase()?.contains(q) == true)
                }
        }
    }

    Scaffold(
        containerColor = GateColors.PaperBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        floatingActionButtonPosition = FabPosition.Center,
        topBar = {
            if (isSelectionMode) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                isSelectionMode = false
                                selectedTxIds = emptySet()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Batal pilih",
                                tint = Color.White
                            )
                        }
                    },
                    title = {
                        Text(
                            text = "${selectedTxIds.size} dipilih untuk WA",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                    },
                    actions = {
                        val allFilteredIds = filteredTransactions.map { it.transaction.id }.toSet()
                        val allSelected = allFilteredIds.isNotEmpty() && allFilteredIds.all { it in selectedTxIds }
                        TextButton(
                            onClick = {
                                selectedTxIds = if (allSelected) {
                                    emptySet()
                                } else {
                                    allFilteredIds
                                }
                            }
                        ) {
                            Text(
                                text = if (allSelected) "Batal Semua" else "Pilih Semua",
                                color = Color(0xFFFDBA74),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = GateColors.HarborNavy,
                        titleContentColor = Color.White
                    )
                )
            } else if (isNavbarSearchActive) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { isNavbarSearchActive = false }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Tutup pencarian",
                                tint = Color.White
                            )
                        }
                    },
                    title = {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Cari Nopol atau No. Kontainer...",
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                ),
                                cursorBrush = SolidColor(Color(0xFFFDBA74)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(navbarSearchFocusRequester)
                            )
                        }
                    },
                    actions = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Hapus semua pencarian",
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
            } else {
                TopAppBar(
                    title = {
                        Column(
                            modifier = Modifier.clickable { showShiftDialog = true }
                        ) {
                            Text(
                                text = "ContainerGate OCR",
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val displayOfficer = session.officerName.ifBlank { activeShift?.officerName.orEmpty() }
                            val shiftSubtitle = activeShift?.let {
                                val base = "${GateRepository.shiftLabel(it.shiftType)} | ${it.shiftDate} | $displayOfficer"
                                if (session.isAuthenticated && realtimeStatus == RealtimeStatus.LIVE) {
                                    "LIVE • $base"
                                } else {
                                    base
                                }
                            } ?: "Menyiapkan shift..."
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (session.isAuthenticated && realtimeStatus != RealtimeStatus.OFFLINE) {
                                    val dotColor = when (realtimeStatus) {
                                        RealtimeStatus.LIVE -> Color(0xFF34D399)
                                        RealtimeStatus.CONNECTING,
                                        RealtimeStatus.RECONNECTING -> Color(0xFFFBBF24)
                                        RealtimeStatus.OFFLINE -> Color.Transparent
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                }
                                Text(
                                    text = shiftSubtitle,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { isNavbarSearchActive = true }) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Cari Nopol atau No. Kontainer",
                                tint = if (searchQuery.isNotBlank()) Color(0xFFFDBA74) else Color.White
                            )
                        }

                        if (session.isAuthenticated) {
                            IconButton(onClick = { showJadwalDialog = true }) {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = "Lihat jadwal shift dari jadwalbsi.rilah.site",
                                    tint = Color.White
                                )
                            }
                        }

                        if (transactions.isNotEmpty() && !isReadOnlyMode) {
                            IconButton(
                                onClick = {
                                    isSelectionMode = true
                                    selectedTxIds = emptySet()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Checklist,
                                    contentDescription = "Pilih beberapa transaksi untuk kirim WhatsApp",
                                    tint = Color.White
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                if (session.isAuthenticated) {
                                    repository.triggerSyncNow()
                                    repository.startRealtime()
                                    scope.launch {
                                        val pulled = repository.pullActiveShiftFromServer()
                                        val msg = pulled.fold(
                                            onSuccess = { count -> "Sinkronisasi selesai ($count data di shift ini)." },
                                            onFailure = { "Gagal menarik data server. Periksa koneksi." }
                                        )
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                    refreshUpdateBanner(force = true)
                                    refreshJadwal(forceRefresh = true)
                                } else {
                                    Toast.makeText(context, "Mode offline aktif. Masuk di Pengaturan untuk sinkronisasi.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            val icon = when {
                                !session.isAuthenticated -> Icons.Default.CloudOff
                                pendingSyncCount > 0 -> Icons.Default.CloudSync
                                else -> Icons.Default.CloudDone
                            }
                            val tint = when {
                                !session.isAuthenticated -> Color(0xFFFCD34D)
                                pendingSyncCount > 0 -> Color(0xFFFDBA74)
                                else -> Color(0xFF6EE7B7)
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = "Sinkronisasi server",
                                tint = tint
                            )
                        }

                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Pengaturan server dan akun",
                                tint = Color.White
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = GateColors.HarborNavy,
                        titleContentColor = Color.White
                    )
                )
            }
        },
        floatingActionButton = {
            if (isSelectionMode) {
                ExtendedFloatingActionButton(
                    onClick = {
                        val selectedItems = transactions
                            .filter { it.transaction.id in selectedTxIds }
                            .sortedBy { it.transaction.displayTimeMillis }
                        if (selectedItems.isEmpty()) {
                            Toast.makeText(context, "Pilih minimal 1 transaksi terlebih dahulu.", Toast.LENGTH_SHORT).show()
                        } else if (selectedItems.size == 1) {
                            isSelectionMode = false
                            selectedTxIds = emptySet()
                            launchSingleWaShare(selectedItems.first())
                        } else {
                            waBatchChoiceItems = selectedItems
                            isSelectionMode = false
                            selectedTxIds = emptySet()
                        }
                    },
                    shape = CircleShape,
                    containerColor = if (selectedTxIds.isNotEmpty()) GateColors.EmeraldText else GateColors.InkSecondary,
                    contentColor = Color.White,
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null
                        )
                    },
                    text = {
                        Text(
                            text = if (isPreparingWaShare) "Menyiapkan..." else "Kirim WA (${selectedTxIds.size})",
                            fontWeight = FontWeight.Bold
                        )
                    }
                )
            } else if (!isReadOnlyMode && !isKeyboardOpen) {
                val isScanLocked = !scanDecision.canScan
                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularScanButton(
                        directionLabel = "IN",
                        isLocked = isScanLocked,
                        containerColor = if (isScanLocked) GateColors.InkSecondary else GateColors.EmeraldText,
                        onClick = { handleScanRequest(DirectionType.IN) }
                    )
                    CircularScanButton(
                        directionLabel = "OUT",
                        isLocked = isScanLocked,
                        containerColor = if (isScanLocked) GateColors.InkSecondary else GateColors.CobaltText,
                        onClick = { handleScanRequest(DirectionType.OUT) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val update = availableUpdate
            if (update != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = GateColors.CobaltBg),
                        border = BorderStroke(1.dp, GateColors.CobaltText.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Pembaruan ${update.tagName} tersedia",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = GateColors.CobaltText
                                    )
                                    Text(
                                        text = "Perbarui langsung tanpa menghapus data shift lokal.",
                                        fontSize = 12.sp,
                                        color = GateColors.InkSecondary
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        val readyApk = downloadedUpdateApk?.takeIf { it.exists() }
                                        if (readyApk != null) {
                                            val res = appUpdateManager.installApk(readyApk)
                                            if (res == InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION) {
                                                Toast.makeText(
                                                    context,
                                                    "Aktifkan izin instalasi aplikasi ini lalu tekan Pasang lagi.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        } else {
                                            isDownloadingUpdate = true
                                            updateProgress = 0f
                                            scope.launch {
                                                val dl = appUpdateManager.downloadApk(update) { pct ->
                                                    updateProgress = pct
                                                }
                                                isDownloadingUpdate = false
                                                dl.onSuccess { file ->
                                                    downloadedUpdateApk = file
                                                    val res = appUpdateManager.installApk(file)
                                                    if (res == InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION) {
                                                        Toast.makeText(
                                                            context,
                                                            "Aktifkan izin instalasi sumber ini, lalu tekan Pasang.",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                }.onFailure { err ->
                                                    Toast.makeText(
                                                        context,
                                                        err.message ?: "Gagal mengunduh update.",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isDownloadingUpdate,
                                    colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = when {
                                            isDownloadingUpdate -> "${(updateProgress * 100).toInt()}%"
                                            downloadedUpdateApk?.exists() == true -> "Pasang"
                                            else -> "Update"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (isDownloadingUpdate) {
                                LinearProgressIndicator(
                                    progress = { updateProgress },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = GateColors.CargoOrange
                                )
                            }
                        }
                    }
                }
            }

            val activeLoginAlert = loginAlert
            if (activeLoginAlert != null && !activeLoginAlert.wasKicked) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = GateColors.AmberBg),
                        border = BorderStroke(1.dp, GateColors.AmberText.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Peringatan Login Perangkat Lain",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = GateColors.AmberText
                                )
                                Text(
                                    text = activeLoginAlert.message,
                                    fontSize = 12.sp,
                                    color = GateColors.InkPrimary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = { repository.dismissLoginAlert() }) {
                                Text("Tutup", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (sessionExpired) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = GateColors.DangerBg),
                        border = BorderStroke(1.dp, GateColors.DangerText.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sesi login telah berakhir",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = GateColors.DangerText
                                )
                                Text(
                                    text = "Data lokal tetap aman. Masuk ulang untuk melanjutkan sinkronisasi.",
                                    fontSize = 12.sp,
                                    color = GateColors.InkPrimary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = onOpenSettings,
                                colors = ButtonDefaults.buttonColors(containerColor = GateColors.HarborNavy),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Masuk Ulang", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (isGuest) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = GateColors.PaperBg),
                        border = BorderStroke(1.dp, GateColors.HarborNavy.copy(alpha = 0.3f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Mode Tamu (Lihat Saja)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = GateColors.HarborNavy
                                )
                                Text(
                                    text = "Anda dapat melihat data live, zoom foto, cari, dan export tanpa mengubah data.",
                                    fontSize = 12.sp,
                                    color = GateColors.InkSecondary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = onOpenSettings,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Akun", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            if (pendingSyncCount > 0 && !isGuest) {
                item {
                    SyncPendingBanner(
                        pendingCount = pendingSyncCount,
                        isAuthenticated = session.isAuthenticated,
                        onSyncClick = {
                            if (session.isAuthenticated) {
                                repository.triggerSyncNow()
                                Toast.makeText(context, "Mengirim $pendingSyncCount transaksi tertunda...", Toast.LENGTH_SHORT).show()
                            } else {
                                onOpenSettings()
                            }
                        }
                    )
                }
            }

            if (!isGuest && (
                scanDecision.reason == ShiftScanReason.OFF_SHIFT ||
                scanDecision.reason == ShiftScanReason.GRACE_PERIOD ||
                scanDecision.reason == ShiftScanReason.ADMIN_BYPASS
            )) {
                item {
                    ShiftScanGuardBanner(
                        decision = scanDecision,
                        isRefreshing = isRefreshingJadwalLock,
                        onSwitchAccount = onOpenSettings,
                        onRefreshJadwal = { refreshJadwal(forceRefresh = true, showUserFeedback = true) }
                    )
                }
            }

            val currentJadwal = jadwalInfo
            if (currentJadwal != null) {
                item {
                    JadwalSummaryCard(
                        jadwal = currentJadwal,
                        activeShift = activeShift,
                        onApplyShift = { date, type ->
                            scope.launch {
                                val officer = session.officerName.ifBlank { activeShift?.officerName ?: currentJadwal.matchedName }
                                val isCurrentNow = date == GateRepository.defaultShiftDate() && type == GateRepository.defaultShiftType()
                                userManuallyBrowsedShift = !isCurrentNow
                                repository.switchShift(date, type, officer)
                                Toast.makeText(
                                    context,
                                    "Shift disesuaikan ke ${GateRepository.shiftLabel(type)} ($date).",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onOpenDialog = { showJadwalDialog = true }
                    )
                }
            }

            item {
                ShiftSummaryCard(
                    activeShift = activeShift,
                    transactions = filteredTransactions,
                    isGuest = isReadOnlyMode,
                    onSwitchShift = { showShiftDialog = true },
                    onExportCsv = {
                        if (activeShift == null || transactions.isEmpty()) {
                            Toast.makeText(context, "Belum ada data transaksi di shift ini.", Toast.LENGTH_SHORT).show()
                        } else {
                            showExportDialog = true
                        }
                    }
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (searchQuery.isNotBlank() && !isNavbarSearchActive) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(GateColors.CobaltBg, RoundedCornerShape(8.dp))
                                .clickable { isNavbarSearchActive = true }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Pencarian aktif: \"$searchQuery\"",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = GateColors.CobaltText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Hapus semua pencarian",
                                    tint = GateColors.CobaltText,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    val unsharedWaCount = transactions.count { !it.transaction.isSharedToWa }
                    val visibleFilters = remember(duplicateTxIds.size) {
                        DashboardFilter.entries.filter { f ->
                            f != DashboardFilter.DUPLICATES || duplicateTxIds.isNotEmpty()
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visibleFilters) { filter ->
                            val chipLabel = when {
                                filter == DashboardFilter.DUPLICATES -> "Duplikat (${duplicateTxIds.size})"
                                filter == DashboardFilter.UNSHARED_WA && unsharedWaCount > 0 -> "${filter.label} ($unsharedWaCount)"
                                else -> filter.label
                            }
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = {
                                    Text(
                                        text = chipLabel,
                                        fontSize = 12.sp,
                                        color = if (filter == DashboardFilter.DUPLICATES && selectedFilter != filter) {
                                            GateColors.DangerText
                                        } else {
                                            Color.Unspecified
                                        },
                                        fontWeight = if (filter == DashboardFilter.DUPLICATES) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            )
                        }
                    }
                }
            }

            if (filteredTransactions.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = GateColors.CardSurface),
                        border = BorderStroke(1.dp, GateColors.BorderSlate),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Belum ada data truk",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = GateColors.InkPrimary
                            )
                            Text(
                                text = if (isReadOnlyMode) {
                                    "Belum ada data transaksi pada shift ini. Tekan Lihat Shift untuk melihat tanggal lain."
                                } else {
                                    "Tekan tombol SCAN IN atau SCAN OUT di bawah untuk memotret truk dan kontainer."
                                },
                                fontSize = 13.sp,
                                color = GateColors.InkSecondary
                            )
                        }
                    }
                }
            } else {
                items(filteredTransactions, key = { it.transaction.id }) { item ->
                    val txId = item.transaction.id
                    TransactionCard(
                        txWithContainers = item,
                        isDuplicate = txId in duplicateTxIds,
                        isGuest = isReadOnlyMode,
                        isSelectionMode = isSelectionMode,
                        isSelected = txId in selectedTxIds,
                        onToggleSelect = { toggleTxSelection(txId) },
                        onLongPress = {
                            if (!isReadOnlyMode && !isSelectionMode) {
                                isSelectionMode = true
                                selectedTxIds = setOf(txId)
                            }
                        },
                        onPhotoClick = { req -> zoomPhoto = req },
                        onWhatsAppClick = {
                            if (!isReadOnlyMode) launchSingleWaShare(item)
                        },
                        onToggleWaShared = {
                            if (isReadOnlyMode) return@TransactionCard
                            val nextShared = !item.transaction.isSharedToWa
                            scope.launch {
                                repository.setTransactionsWaShared(listOf(txId), nextShared)
                                Toast.makeText(
                                    context,
                                    if (nextShared) {
                                        "${item.transaction.licensePlate} ditandai sudah dikirim WA."
                                    } else {
                                        "${item.transaction.licensePlate} ditandai belum dikirim WA."
                                    },
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onEditClick = {
                            if (!isReadOnlyMode) onEditTransaction(txId)
                        },
                        onDeleteClick = {
                            if (!isReadOnlyMode) pendingDeleteTx = item
                        }
                    )
                }
            }
        }

        // Floating Scroll-to-Top button (appears once scrolled past top cards)
        if (showScrollToTop && pendingUndoDeleteTx == null) {
            val scrollBtnBottom = if (!isReadOnlyMode && !isKeyboardOpen) 104.dp else 20.dp
            Surface(
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                shape = CircleShape,
                color = GateColors.HarborNavy,
                contentColor = Color.White,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = scrollBtnBottom)
                    .size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "Kembali ke atas",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // Floating Bottom Pop-up Undo Bar (always visible regardless of scroll position)
        val undoTx = pendingUndoDeleteTx
        if (undoTx != null) {
            val bottomOffset = if (!isGuest && !isKeyboardOpen) 100.dp else 16.dp
            Surface(
                color = GateColors.HarborNavy,
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = bottomOffset)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Transaksi ${undoTx.transaction.licensePlate} dihapus",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color.White
                        )
                        Text(
                            text = "Ketuk Urungkan dalam 6 detik untuk membatalkan.",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = { undoPendingDelete() },
                        colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Urungkan", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        }
    }

    if (waBatchChoiceItems.isNotEmpty()) {
        val chosen = waBatchChoiceItems
        AlertDialog(
            onDismissRequest = { waBatchChoiceItems = emptyList() },
            title = { Text("Kirim ${chosen.size} Transaksi ke WA", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "WhatsApp membatasi 1 pengiriman menjadi 1 bubble chat. Pilih cara kirim:",
                        fontSize = 13.sp,
                        color = GateColors.InkSecondary
                    )
                    Button(
                        onClick = {
                            waBatchChoiceItems = emptyList()
                            waSeparateQueue = chosen
                            waQueueIndex = 0
                            launchSingleWaShare(chosen.first()) {
                                waQueueIndex = 1
                            }
                        },
                        enabled = !isPreparingWaShare,
                        colors = ButtonDefaults.buttonColors(containerColor = GateColors.EmeraldText),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Kirim Terpisah (${chosen.size} Bubble Chat)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Antrean 1 per 1. Tiap truk dan fotonya jadi bubble terpisah.",
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            waBatchChoiceItems = emptyList()
                            launchCombinedWaShare(chosen)
                        },
                        enabled = !isPreparingWaShare,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Gabung 1 Pesan (${chosen.size} truk)",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { waBatchChoiceItems = emptyList() }) {
                    Text("Batal")
                }
            }
        )
    }

    if (waSeparateQueue.isNotEmpty() && waQueueIndex in waSeparateQueue.indices && waQueueIndex > 0) {
        val currentItem = waSeparateQueue[waQueueIndex]
        val stepNumber = waQueueIndex + 1
        val totalCount = waSeparateQueue.size
        val photoCount = listOf(currentItem.transaction.truckPhotoPath)
            .plus(currentItem.sortedContainers.map { it.containerPhotoPath })
            .count { hasDisplayablePhoto(it) }
        val captionPreview = whatsAppShareHelper.buildCaption(currentItem)

        AlertDialog(
            onDismissRequest = {
                if (!isPreparingWaShare) {
                    waSeparateQueue = emptyList()
                    waQueueIndex = 0
                }
            },
            title = {
                Text(
                    text = "Antrean WA Terpisah ($stepNumber/$totalCount)",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Transaksi sebelumnya sudah dibuka di WhatsApp. Ketuk tombol di bawah untuk mengirim bubble berikutnya:",
                        fontSize = 12.sp,
                        color = GateColors.InkSecondary
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = GateColors.PaperBg),
                        border = BorderStroke(1.dp, GateColors.BorderSlate),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = captionPreview,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = GateColors.InkPrimary
                            )
                            Text(
                                text = if (photoCount > 0) "$photoCount foto ikut terlampir" else "Tanpa foto",
                                fontSize = 11.sp,
                                color = GateColors.InkSecondary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val isLast = waQueueIndex >= totalCount - 1
                        launchSingleWaShare(currentItem) {
                            if (isLast) {
                                waSeparateQueue = emptyList()
                                waQueueIndex = 0
                                Toast.makeText(
                                    context,
                                    "Semua $totalCount transaksi selesai dikirim ke WhatsApp.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                waQueueIndex += 1
                            }
                        }
                    },
                    enabled = !isPreparingWaShare,
                    colors = ButtonDefaults.buttonColors(containerColor = GateColors.EmeraldText)
                ) {
                    Text(
                        text = if (isPreparingWaShare) "Menyiapkan..." else "Kirim WA ($stepNumber/$totalCount)",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (waQueueIndex < totalCount - 1) {
                        TextButton(
                            onClick = { waQueueIndex += 1 },
                            enabled = !isPreparingWaShare
                        ) {
                            Text("Lewati")
                        }
                    }
                    TextButton(
                        onClick = {
                            waSeparateQueue = emptyList()
                            waQueueIndex = 0
                        },
                        enabled = !isPreparingWaShare
                    ) {
                        Text("Selesai")
                    }
                }
            }
        )
    }

    if (showJadwalDialog) {
        JadwalShiftDialog(
            initialJadwal = jadwalInfo,
            activeShift = activeShift,
            onFetchWeek = { offset, force ->
                repository.fetchJadwalShift(weekOffset = offset, forceRefresh = force).also { res ->
                    if (offset == 0) {
                        res.onSuccess { jadwalInfo = it }
                    }
                }
            },
            onSelectShift = { date, type ->
                scope.launch {
                    val officer = session.officerName.ifBlank { activeShift?.officerName ?: jadwalInfo?.matchedName ?: "rizki" }
                    val isCurrentNow = date == GateRepository.defaultShiftDate() && type == GateRepository.defaultShiftType()
                    userManuallyBrowsedShift = !isCurrentNow
                    repository.switchShift(date, type, officer)
                    showJadwalDialog = false
                    Toast.makeText(
                        context,
                        "Membuka shift ${GateRepository.shiftLabel(type)} ($date).",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = { showJadwalDialog = false }
        )
    }

    if (showShiftDialog && activeShift != null) {
        SwitchShiftDialog(
            current = activeShift!!.copy(
                officerName = session.officerName.ifBlank { activeShift!!.officerName }
            ),
            isAuthenticated = session.isAuthenticated,
            onDismiss = { showShiftDialog = false },
            onSave = { date, type, officer ->
                scope.launch {
                    val isCurrentNow = date == GateRepository.defaultShiftDate() && type == GateRepository.defaultShiftType()
                    userManuallyBrowsedShift = !isCurrentNow
                    repository.switchShift(date, type, officer)
                    showShiftDialog = false
                }
            }
        )
    }

    val mismatchDir = pendingShiftMismatchDirection
    if (mismatchDir != null && activeShift != null) {
        val nowMs = System.currentTimeMillis()
        val expectedDate = GateRepository.defaultShiftDate(nowMs)
        val expectedType = GateRepository.defaultShiftType(nowMs)
        AlertDialog(
            onDismissRequest = { pendingShiftMismatchDirection = null },
            title = {
                Text(
                    text = "Shift Berjalan Sudah Berubah",
                    fontWeight = FontWeight.Bold,
                    color = GateColors.HarborNavy
                )
            },
            text = {
                Text(
                    text = "Layar saat ini masih membuka shift ${activeShift!!.shiftType} (${activeShift!!.shiftDate}), sedangkan sekarang sudah masuk shift $expectedType ($expectedDate).\n\nIngin langsung pindah ke shift $expectedType sebelum scan?",
                    fontSize = 13.sp,
                    color = GateColors.InkPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val dir = mismatchDir
                        pendingShiftMismatchDirection = null
                        scope.launch {
                            val officer = session.officerName.ifBlank { activeShift?.officerName ?: "Petugas Gerbang" }
                            userManuallyBrowsedShift = false
                            repository.switchShift(expectedDate, expectedType, officer)
                            onStartScan(dir)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange)
                ) {
                    Text("Pindah ke $expectedType & Scan", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { pendingShiftMismatchDirection = null }) {
                        Text("Batal")
                    }
                    OutlinedButton(
                        onClick = {
                            val dir = mismatchDir
                            pendingShiftMismatchDirection = null
                            onStartScan(dir)
                        }
                    ) {
                        Text("Tetap di Shift Ini", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        )
    }

    if (showExportDialog && activeShift != null) {
        ExportShiftDialog(
            onDismiss = { showExportDialog = false },
            onExport = { dirFilter, fmt ->
                showExportDialog = false
                val shift = activeShift!!
                scope.launch {
                    val list = repository.getTransactionsForExport(shift.id)
                    val out = shiftExportManager.exportAndShare(shift, list, dirFilter, fmt)
                    if (out == null) {
                        Toast.makeText(context, "Tidak ada data sesuai pilihan arah.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showScanLockedDialog) {
        ScanLockedDialog(
            decision = scanDecision,
            accountName = session.officerName.ifBlank { session.userEmail },
            isRefreshing = isRefreshingJadwalLock,
            onSwitchAccount = {
                showScanLockedDialog = false
                onOpenSettings()
            },
            onRefreshJadwal = {
                scope.launch {
                    isRefreshingJadwalLock = true
                    val res = repository.fetchJadwalShift(weekOffset = 0, forceRefresh = true)
                    isRefreshingJadwalLock = false
                    res.onSuccess { data ->
                        jadwalInfo = data
                        val now = System.currentTimeMillis()
                        clockTickMillis = now
                        val updated = ShiftScanGuard.evaluate(session, data, now)
                        if (updated.canScan) {
                            showScanLockedDialog = false
                            Toast.makeText(context, "Jadwal diperbarui. Scan sekarang terbuka.", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Jadwal diperbarui. Akun ini masih di luar shift aktif.", Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Gagal memuat ulang jadwal.", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { showScanLockedDialog = false }
        )
    }

    zoomPhoto?.let { req ->
        PhotoZoomDialog(
            photo = req,
            onDismiss = { zoomPhoto = null }
        )
    }

    pendingDeleteTx?.let { target ->
        val plate = target.transaction.licensePlate
        val containersText = target.sortedContainers.joinToString(", ") { it.containerNumber }
        AlertDialog(
            onDismissRequest = { if (!isDeletingTx) pendingDeleteTx = null },
            title = { Text("Hapus Transaksi?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Transaksi $plate ($containersText) beserta fotonya akan dihapus dari perangkat ini dan dari server (jika sudah tersinkron & online).",
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteTx = null
                        scheduleUndoableDelete(target)
                    },
                    enabled = !isDeletingTx,
                    colors = ButtonDefaults.buttonColors(containerColor = GateColors.DangerText)
                ) {
                    Text("Hapus", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteTx = null },
                    enabled = !isDeletingTx
                ) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun CircularScanButton(
    directionLabel: String,
    isLocked: Boolean,
    containerColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        contentColor = Color.White,
        shadowElevation = 6.dp,
        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.32f)),
        modifier = Modifier.size(76.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.AddAPhoto,
                contentDescription = "Scan $directionLabel",
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "SCAN",
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                lineHeight = 10.sp,
                color = Color.White.copy(alpha = 0.88f)
            )
            Text(
                text = directionLabel,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
                lineHeight = 15.sp,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ShiftScanGuardBanner(
    decision: ShiftScanDecision,
    isRefreshing: Boolean,
    onSwitchAccount: () -> Unit,
    onRefreshJadwal: () -> Unit
) {
    val (bgColor, accentColor, icon) = when (decision.reason) {
        ShiftScanReason.OFF_SHIFT -> Triple(GateColors.DangerBg, GateColors.DangerText, Icons.Default.Lock)
        ShiftScanReason.GRACE_PERIOD -> Triple(GateColors.AmberBg, GateColors.AmberText, Icons.Default.Schedule)
        ShiftScanReason.ADMIN_BYPASS -> Triple(GateColors.CobaltBg, GateColors.CobaltText, Icons.Default.VerifiedUser)
        else -> return
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = decision.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = accentColor
                    )
                    Text(
                        text = decision.message,
                        fontSize = 12.sp,
                        color = GateColors.InkPrimary
                    )
                }
            }

            if (decision.reason == ShiftScanReason.OFF_SHIFT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onSwitchAccount,
                        colors = ButtonDefaults.buttonColors(containerColor = GateColors.HarborNavy),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Ganti Akun", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onRefreshJadwal,
                        enabled = !isRefreshing,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (isRefreshing) "Memeriksa..." else "Cek Jadwal Lagi",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanLockedDialog(
    decision: ShiftScanDecision,
    accountName: String,
    isRefreshing: Boolean,
    onSwitchAccount: () -> Unit,
    onRefreshJadwal: () -> Unit,
    onDismiss: () -> Unit
) {
    val shiftLabel = GateRepository.shiftLabel(decision.currentShiftType)
    val myScheduleText = decision.userEntryToday?.label ?: "Tidak terjadwal / OFF"
    val scheduledText = decision.scheduledOfficers.joinToString(", ").ifBlank { "-" }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = GateColors.DangerText
            )
        },
        title = {
            Text(
                text = "Scan Dikunci",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Akun \"$accountName\" tidak sedang bertugas pada shift aktif saat ini. Silakan masuk menggunakan akun petugas yang terjadwal.",
                    fontSize = 13.sp,
                    color = GateColors.InkPrimary
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GateColors.PaperBg, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Shift Aktif: $shiftLabel (${decision.currentShiftDate})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GateColors.InkPrimary
                    )
                    Text(
                        text = "Petugas Terjadwal: $scheduledText",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GateColors.HarborNavy
                    )
                    Text(
                        text = "Jadwal Akun Ini: $myScheduleText",
                        fontSize = 12.sp,
                        color = GateColors.InkSecondary
                    )
                }

                Text(
                    text = "Catatan: Masa tenggang ganti shift otomatis terbuka 30 menit sebelum & sesudah jam 08:00 dan 20:00 WIB (07:30-08:30 dan 19:30-20:30 WIB).",
                    fontSize = 11.sp,
                    color = GateColors.InkSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onSwitchAccount,
                colors = ButtonDefaults.buttonColors(containerColor = GateColors.HarborNavy)
            ) {
                Text("Ganti Akun", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onRefreshJadwal,
                    enabled = !isRefreshing
                ) {
                    Text(if (isRefreshing) "Memuat..." else "Muat Ulang")
                }
                TextButton(onClick = onDismiss) {
                    Text("Tutup")
                }
            }
        }
    )
}

@Composable
private fun SyncPendingBanner(
    pendingCount: Int,
    isAuthenticated: Boolean,
    onSyncClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = GateColors.AmberBg),
        border = BorderStroke(1.dp, GateColors.AmberText.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$pendingCount transaksi belum tersinkron",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = GateColors.AmberText
                )
                Text(
                    text = if (isAuthenticated) {
                        "Akan dikirim otomatis saat koneksi stabil."
                    } else {
                        "Masuk akun di Pengaturan untuk mengirim ke server."
                    },
                    fontSize = 12.sp,
                    color = GateColors.InkSecondary
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onSyncClick,
                colors = ButtonDefaults.buttonColors(containerColor = GateColors.HarborNavy),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(if (isAuthenticated) "Sync" else "Masuk", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ShiftSummaryCard(
    activeShift: ShiftSessionEntity?,
    transactions: List<TransactionWithContainers>,
    isGuest: Boolean = false,
    onSwitchShift: () -> Unit,
    onExportCsv: () -> Unit
) {
    val totalTrucks = transactions.size
    val inContainers = transactions
        .filter { it.transaction.direction == DirectionType.IN }
        .flatMap { it.containers }
    val outContainers = transactions
        .filter { it.transaction.direction == DirectionType.OUT }
        .flatMap { it.containers }
    val allContainers = inContainers + outContainers

    val inCount = inContainers.size
    val outCount = outContainers.size
    val in20 = inContainers.count { it.sizeFeet == ContainerSize.FT_20 }
    val in40 = inContainers.count { it.sizeFeet == ContainerSize.FT_40 }
    val out20 = outContainers.count { it.sizeFeet == ContainerSize.FT_20 }
    val out40 = outContainers.count { it.sizeFeet == ContainerSize.FT_40 }

    val c20 = in20 + out20
    val c40 = in40 + out40
    val fl = allContainers.count { it.loadStatus == LoadStatus.FL }
    val mt = allContainers.count { it.loadStatus == LoadStatus.MT }
    val waSent = transactions.count { it.transaction.isSharedToWa }
    val waUnsent = totalTrucks - waSent

    val isNightShift = activeShift?.shiftType == ShiftType.MALAM
    val nightStartDate = activeShift?.shiftDate.orEmpty()
    val nightNextDate = remember(nightStartDate) {
        if (nightStartDate.isNotBlank()) GateRepository.addDays(nightStartDate, 1) else ""
    }

    var beforeIn20 = 0
    var beforeIn40 = 0
    var beforeOut20 = 0
    var beforeOut40 = 0
    var afterIn20 = 0
    var afterIn40 = 0
    var afterOut20 = 0
    var afterOut40 = 0

    if (isNightShift) {
        for (item in transactions) {
            val tx = item.transaction
            val hour = Calendar.getInstance().apply { timeInMillis = tx.displayTimeMillis }.get(Calendar.HOUR_OF_DAY)
            val isNextDay = hour in 0..7 || (nightNextDate.isNotBlank() && tx.shiftDate == nightNextDate)
            for (c in item.containers) {
                val is20 = c.sizeFeet == ContainerSize.FT_20
                val is40 = c.sizeFeet == ContainerSize.FT_40
                if (isNextDay) {
                    if (tx.direction == DirectionType.IN) {
                        if (is20) afterIn20++ else if (is40) afterIn40++
                    } else if (tx.direction == DirectionType.OUT) {
                        if (is20) afterOut20++ else if (is40) afterOut40++
                    }
                } else {
                    if (tx.direction == DirectionType.IN) {
                        if (is20) beforeIn20++ else if (is40) beforeIn40++
                    } else if (tx.direction == DirectionType.OUT) {
                        if (is20) beforeOut20++ else if (is40) beforeOut40++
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
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ringkasan Shift Aktif",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = GateColors.InkPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onSwitchShift,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(if (isGuest) "Lihat Shift" else "Ganti Shift", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onExportCsv,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Export", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatPill("Truk", totalTrucks.toString(), GateColors.InkPrimary)
                StatPill("IN", inCount.toString(), GateColors.EmeraldText)
                StatPill("OUT", outCount.toString(), GateColors.CobaltText)
                StatPill("20'", c20.toString(), GateColors.InkPrimary)
                StatPill("40'", c40.toString(), GateColors.InkPrimary)
                StatPill("FL/MT", "$fl/$mt", GateColors.InkPrimary)
            }

            HorizontalDivider(color = GateColors.BorderSlate)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "IN: ${in20}x20' | ${in40}x40'",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GateColors.EmeraldText
                )
                Text(
                    text = "OUT: ${out20}x20' | ${out40}x40'",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GateColors.CobaltText
                )
            }

            if (isNightShift && nightStartDate.isNotBlank()) {
                HorizontalDivider(color = GateColors.BorderSlate)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Rincian Shift Malam (Sebelum & Sesudah 00:00)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = GateColors.HarborNavy
                    )
                    NightShiftDaySplitRow(
                        dateText = formatCompactDayMonth(nightStartDate),
                        windowText = "20:00-23:59",
                        in20 = beforeIn20,
                        in40 = beforeIn40,
                        out20 = beforeOut20,
                        out40 = beforeOut40
                    )
                    NightShiftDaySplitRow(
                        dateText = formatCompactDayMonth(nightNextDate),
                        windowText = "00:00-07:59 (+1)",
                        in20 = afterIn20,
                        in40 = afterIn40,
                        out20 = afterOut20,
                        out40 = afterOut40
                    )
                }
            }

            if (totalTrucks > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Status Kirim WA: $waSent/$totalTrucks terkirim",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (waUnsent == 0) GateColors.EmeraldText else GateColors.InkSecondary
                    )
                    if (waUnsent > 0) {
                        Text(
                            text = "$waUnsent belum WA",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = GateColors.AmberText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NightShiftDaySplitRow(
    dateText: String,
    windowText: String,
    in20: Int,
    in40: Int,
    out20: Int,
    out40: Int
) {
    val inTotal = in20 + in40
    val outTotal = out20 + out40
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(GateColors.PaperBg, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dateText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = GateColors.InkPrimary
            )
            Text(
                text = windowText,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = GateColors.InkSecondary
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "IN $inTotal (${in20}x20' | ${in40}x40')",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = GateColors.EmeraldText
            )
            Text(
                text = "OUT $outTotal (${out20}x20' | ${out40}x40')",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = GateColors.CobaltText
            )
        }
    }
}

private fun formatCompactDayMonth(ymd: String): String {
    val parts = ymd.split("-")
    if (parts.size != 3) return ymd
    val monthNames = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    )
    val year = parts[0]
    val monthIdx = (parts[1].toIntOrNull() ?: 1) - 1
    val day = parts[2].toIntOrNull() ?: return ymd
    val monthLabel = monthNames.getOrElse(monthIdx) { parts[1] }
    return "$day $monthLabel $year"
}

@Composable
private fun StatPill(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, fontSize = 11.sp, color = GateColors.InkSecondary)
        Text(
            text = value,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = valueColor
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransactionCard(
    txWithContainers: TransactionWithContainers,
    isDuplicate: Boolean = false,
    isGuest: Boolean = false,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onLongPress: () -> Unit,
    onPhotoClick: (ZoomPhotoRequest) -> Unit,
    onWhatsAppClick: () -> Unit,
    onToggleWaShared: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val tx = txWithContainers.transaction
    val items = txWithContainers.sortedContainers
    val isIn = tx.direction == DirectionType.IN

    val syncBg = when (tx.syncStatus) {
        SyncStatus.SYNCED -> GateColors.EmeraldBg
        SyncStatus.FAILED -> GateColors.DangerBg
        else -> GateColors.AmberBg
    }
    val syncFg = when (tx.syncStatus) {
        SyncStatus.SYNCED -> GateColors.EmeraldText
        SyncStatus.FAILED -> GateColors.DangerText
        else -> GateColors.AmberText
    }
    val syncLabel = when (tx.syncStatus) {
        SyncStatus.SYNCED -> "Tersinkron"
        SyncStatus.FAILED -> "Gagal Sync"
        else -> "Menunggu"
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) Color(0xFFF0F5FA) else GateColors.CardSurface
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) GateColors.HarborNavy else GateColors.BorderSlate
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.combinedClickable(
            onClick = {
                if (isSelectionMode) onToggleSelect()
            },
            onLongClick = onLongPress
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    if (isSelectionMode) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggleSelect() },
                            colors = CheckboxDefaults.colors(checkedColor = GateColors.HarborNavy),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = SyncApiService.formatDisplayTime(tx.displayTimeMillis),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = GateColors.InkPrimary
                        )
                        Text(
                            text = formatCompactDateLabel(tx.shiftDate),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.sp,
                            color = GateColors.InkSecondary
                        )
                    }
                    StatusBadge(
                        text = tx.direction,
                        bg = if (isIn) GateColors.EmeraldBg else GateColors.CobaltBg,
                        fg = if (isIn) GateColors.EmeraldText else GateColors.CobaltText
                    )
                    if (isDuplicate) {
                        StatusBadge(
                            text = "DUPLIKAT",
                            bg = GateColors.DangerBg,
                            fg = GateColors.DangerText
                        )
                    }
                    Text(
                        text = tx.licensePlate,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = GateColors.InkPrimary
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isGuest) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (tx.isSharedToWa) GateColors.EmeraldBg else GateColors.AmberBg)
                                .clickable { onToggleWaShared() }
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (tx.isSharedToWa) "WA Terkirim" else "Belum WA",
                                color = if (tx.isSharedToWa) GateColors.EmeraldText else GateColors.AmberText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    StatusBadge(text = syncLabel, bg = syncBg, fg = syncFg)
                }
            }

            HorizontalDivider(color = GateColors.BorderSlate)

            items.forEach { c ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "#${c.sequenceOrder}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = GateColors.InkSecondary
                        )
                        Text(
                            text = c.containerNumber,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = GateColors.InkPrimary
                        )
                        StatusBadge(
                            text = if (c.isIsoValid) "ISO OK" else "Cek",
                            bg = if (c.isIsoValid) GateColors.EmeraldBg else GateColors.AmberBg,
                            fg = if (c.isIsoValid) GateColors.EmeraldText else GateColors.AmberText
                        )
                    }

                    val meta = buildString {
                        if (!c.isoCode.isNullOrBlank()) append("${c.isoCode} ")
                        append("${c.sizeFeet} ${c.containerType} | ${c.loadStatus}")
                    }
                    Text(
                        text = meta,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = GateColors.InkSecondary
                    )
                }
            }

            if (!tx.updatedBy.isNullOrBlank()) {
                Text(
                    text = "Diedit oleh: ${tx.updatedBy}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = GateColors.AmberText
                )
            }

            // Thumbnails + Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val photoRequests = buildList {
                        if (tx.truckPhotoPath.isNotBlank()) {
                            add(ZoomPhotoRequest("Foto Truk (${tx.licensePlate})", tx.truckPhotoPath))
                        }
                        items.forEach { c ->
                            if (c.containerPhotoPath.isNotBlank()) {
                                add(
                                    ZoomPhotoRequest(
                                        "Kontainer ${c.sequenceOrder} (${c.containerNumber})",
                                        c.containerPhotoPath
                                    )
                                )
                            }
                        }
                    }
                    photoRequests.take(3).forEach { req ->
                        if (hasDisplayablePhoto(req.filePath)) {
                            AsyncImage(
                                model = toCoilPhotoModel(req.filePath),
                                contentDescription = "Perbesar ${req.title}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(GateColors.PaperBg)
                                    .clickable { onPhotoClick(req) }
                            )
                        }
                    }
                }

                if (!isGuest) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Hapus transaksi ${tx.licensePlate}",
                                tint = GateColors.DangerText
                            )
                        }
                        OutlinedButton(
                            onClick = onEditClick,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Edit", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (tx.isSharedToWa) {
                            OutlinedButton(
                                onClick = onWhatsAppClick,
                                border = BorderStroke(1.dp, GateColors.EmeraldText.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = GateColors.EmeraldText),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("WA Lagi", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Button(
                                onClick = onWhatsAppClick,
                                colors = ButtonDefaults.buttonColors(containerColor = GateColors.EmeraldText),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("WA", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Petugas: ${tx.officerName}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = GateColors.InkSecondary
                    )
                }
            }
        }
    }
}

private fun formatCompactDateLabel(ymd: String): String {
    val parts = ymd.split("-")
    if (parts.size != 3) return ymd
    val monthIdx = (parts[1].toIntOrNull() ?: return ymd) - 1
    val day = parts[2].toIntOrNull() ?: return ymd
    val months = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
    val monthName = months.getOrNull(monthIdx) ?: return ymd
    return "$day $monthName"
}

@Composable
private fun StatusBadge(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SwitchShiftDialog(
    current: ShiftSessionEntity,
    isAuthenticated: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    val context = LocalContext.current
    var date by remember { mutableStateOf(current.shiftDate) }
    var shiftType by remember { mutableStateOf(current.shiftType) }
    var officerName by remember { mutableStateOf(current.officerName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Atur Shift Aktif", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = GateColors.CobaltBg),
                    border = BorderStroke(1.dp, GateColors.CobaltText.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Kegunaan Atur Shift Aktif",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = GateColors.CobaltText
                        )
                        Text(
                            text = "Menentukan shift (tanggal + PAGI/MALAM) yang sedang dibuka di layar utama, termasuk tujuan simpan scan baru, data yang ditarik dari server (online), dan bahan Export Excel/CSV. Mengganti shift tidak menghapus data shift lain.",
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = GateColors.InkPrimary
                        )
                    }
                }

                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Tanggal Mulai Shift (YYYY-MM-DD)") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val parts = date.split("-")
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
                                    { _, year, monthZero, dayOfMonth ->
                                        date = String.format(
                                            Locale.US,
                                            "%04d-%02d-%02d",
                                            year,
                                            monthZero + 1,
                                            dayOfMonth
                                        )
                                    },
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH),
                                    cal.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = "Pilih tanggal shift",
                                tint = GateColors.HarborNavy
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ShiftType.PAGI to "PAGI (08-20)",
                        ShiftType.MALAM to "MALAM (20-08)"
                    ).forEach { (type, label) ->
                        val selected = shiftType == type
                        Button(
                            onClick = { shiftType = type },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selected) GateColors.HarborNavy else GateColors.PaperBg,
                                contentColor = if (selected) Color.White else GateColors.InkPrimary
                            )
                        ) {
                            Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
                OutlinedTextField(
                    value = officerName,
                    onValueChange = { officerName = it },
                    label = { Text("Nama Petugas") },
                    supportingText = {
                        Text(
                            text = if (isAuthenticated) {
                                "Saat online, nama petugas otomatis mengikuti akun Anda di Pengaturan."
                            } else {
                                "Mode offline: nama ini dicatat pada scan baru hingga Anda masuk akun."
                            },
                            fontSize = 11.sp
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(date.trim(), shiftType, officerName.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange)
            ) {
                Text("Buka Shift Ini")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun ExportShiftDialog(
    onDismiss: () -> Unit,
    onExport: (ExportDirectionFilter, ExportFormat) -> Unit
) {
    var selectedDir by remember { mutableStateOf(ExportDirectionFilter.BOTH) }
    var selectedFormat by remember { mutableStateOf(ExportFormat.XLSX) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export Data Shift", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pilih Arah Transaksi", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = GateColors.InkSecondary)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExportDirectionFilter.entries.forEach { dir ->
                        val active = selectedDir == dir
                        Button(
                            onClick = { selectedDir = dir },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) GateColors.HarborNavy else GateColors.PaperBg,
                                contentColor = if (active) Color.White else GateColors.InkPrimary
                            )
                        ) {
                            Text(dir.label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                }

                Text("Format File", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = GateColors.InkSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportFormat.entries.forEach { fmt ->
                        val active = selectedFormat == fmt
                        Button(
                            onClick = { selectedFormat = fmt },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) GateColors.CargoOrange else GateColors.PaperBg,
                                contentColor = if (active) Color.White else GateColors.InkPrimary
                            )
                        ) {
                            Text(fmt.label, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onExport(selectedDir, selectedFormat) },
                colors = ButtonDefaults.buttonColors(containerColor = GateColors.CargoOrange)
            ) {
                Text("Export Sekarang", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
