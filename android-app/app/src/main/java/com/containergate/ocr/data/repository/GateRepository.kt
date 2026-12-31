package com.containergate.ocr.data.repository

import android.content.Context
import com.containergate.ocr.data.local.ContainerItemEntity
import com.containergate.ocr.data.local.ContainerType
import com.containergate.ocr.data.local.GateDao
import com.containergate.ocr.data.local.GateTransactionEntity
import com.containergate.ocr.data.local.SessionPreferences
import com.containergate.ocr.data.local.ShiftSessionEntity
import com.containergate.ocr.data.local.ShiftType
import com.containergate.ocr.data.local.SyncStatus
import com.containergate.ocr.data.local.TransactionWithContainers
import com.containergate.ocr.data.local.UserSessionState
import com.containergate.ocr.data.remote.JadwalShiftResponse
import com.containergate.ocr.data.remote.LoginResult
import com.containergate.ocr.data.remote.PocketBaseRealtimeClient
import com.containergate.ocr.data.remote.RealtimeStatus
import com.containergate.ocr.data.remote.RemoteLoginEvent
import com.containergate.ocr.data.remote.SyncApiService
import com.containergate.ocr.data.remote.UnauthorizedSessionException
import com.containergate.ocr.media.PrivatePhotoStorage
import com.containergate.ocr.worker.TransactionSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

data class LocalPhotoCacheStats(
    val fileCount: Int,
    val totalBytes: Long
)

data class LoginAlertInfo(
    val deviceLabel: String,
    val ipAddress: String,
    val clientType: String,
    val wasKicked: Boolean,
    val message: String
)

data class ContainerDraft(
    val clientItemId: String = UUID.randomUUID().toString(),
    val containerNumber: String = "",
    val isoCode: String = "",
    val sizeFeet: String = "40'",
    val containerType: String = ContainerType.DRY,
    val loadStatus: String = "FL",
    val isIsoValid: Boolean = false,
    val containerPhotoPath: String = "",
    val remoteRecordId: String? = null,
    val rawOcrContainer: String? = null,
    val rawOcrIso: String? = null
)

class GateRepository(
    private val context: Context,
    private val dao: GateDao,
    private val sessionPreferences: SessionPreferences,
    private val syncApiService: SyncApiService,
    private val photoStorage: PrivatePhotoStorage
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pullMutex = Mutex()
    private val refreshMutex = Mutex()
    private var debouncedPullJob: Job? = null
    private val _sessionExpired = MutableStateFlow(false)
    private val _loginAlert = MutableStateFlow<LoginAlertInfo?>(null)

    private val realtimeClient = PocketBaseRealtimeClient(
        onConnected = { schedulePull(delayMs = 50L) },
        onRemoteChange = { schedulePull(delayMs = 450L) },
        onLoginEvent = { ev -> handleRemoteLoginEvent(ev) }
    )

    val sessionFlow: StateFlow<UserSessionState> = sessionPreferences.session
    val realtimeStatus: StateFlow<RealtimeStatus> = realtimeClient.status
    val sessionExpiredFlow: StateFlow<Boolean> = _sessionExpired.asStateFlow()
    val loginAlertFlow: StateFlow<LoginAlertInfo?> = _loginAlert.asStateFlow()

    fun dismissLoginAlert() {
        _loginAlert.value = null
    }

    private fun handleRemoteLoginEvent(ev: RemoteLoginEvent) {
        val session = sessionPreferences.getCurrent()
        if (!session.isAuthenticated) return
        if (session.userId.isNotBlank() && ev.userId != session.userId) return
        if (ev.sessionId.isNotBlank() && ev.sessionId == session.androidSessionId) return

        val role = session.userRole.lowercase()
        val shouldKickSingleSession = ev.clientType == "android" && (role == "officer" || role == "planner")
        val deviceText = ev.deviceLabel.ifBlank { if (ev.clientType == "android") "Perangkat Android lain" else "Browser Web" }
        val ipText = ev.ipAddress.ifBlank { "-" }

        if (shouldKickSingleSession) {
            stopRealtime()
            sessionPreferences.logout()
            _sessionExpired.value = false
            _loginAlert.value = LoginAlertInfo(
                deviceLabel = deviceText,
                ipAddress = ipText,
                clientType = ev.clientType,
                wasKicked = true,
                message = "Akun Anda baru saja masuk di $deviceText (IP: $ipText). Perangkat ini otomatis keluar demi keamanan 1 akun 1 perangkat."
            )
        } else {
            _loginAlert.value = LoginAlertInfo(
                deviceLabel = deviceText,
                ipAddress = ipText,
                clientType = ev.clientType,
                wasKicked = false,
                message = "Perangkat lain baru saja masuk memakai akun Anda: $deviceText (IP: $ipText)."
            )
        }
    }

    fun startRealtime() {
        val session = sessionPreferences.getCurrent()
        if (session.isAuthenticated && session.normalizedServerUrl.isNotBlank()) {
            realtimeClient.start(session.normalizedServerUrl, session.authToken)
        } else {
            realtimeClient.stop()
        }
    }

    fun stopRealtime() {
        debouncedPullJob?.cancel()
        debouncedPullJob = null
        realtimeClient.stop()
    }

    fun schedulePull(delayMs: Long = 350L) {
        debouncedPullJob?.cancel()
        debouncedPullJob = repoScope.launch {
            if (delayMs > 0L) delay(delayMs)
            pullActiveShiftFromServer()
        }
    }

    /**
     * Pulls all transactions & container items for the currently active shift from PocketBase
     * and atomically merges them into Room without touching local unsynced edits.
     */
    suspend fun pullActiveShiftFromServer(): Result<Int> = pullMutex.withLock {
        val session = sessionPreferences.getCurrent()
        if (!session.isAuthenticated || session.normalizedServerUrl.isBlank()) {
            return Result.success(0)
        }
        val activeShift = ensureActiveShift()
        val fetched = syncApiService.fetchShiftTransactions(
            serverUrl = session.normalizedServerUrl,
            authToken = session.authToken,
            shiftDate = activeShift.shiftDate,
            shiftType = activeShift.shiftType
        )
        fetched.map { remoteList ->
            val mapped = remoteList.map { rTx ->
                val txEntity = GateTransactionEntity(
                    id = 0L,
                    clientTxId = rTx.clientTxId,
                    shiftSessionId = activeShift.id,
                    shiftDate = rTx.shiftDate,
                    shiftType = rTx.shiftType,
                    officerName = rTx.officerName,
                    licensePlate = rTx.licensePlate,
                    direction = rTx.direction,
                    capturedAtMillis = rTx.capturedAtMillis,
                    displayTimeMillis = rTx.displayTimeMillis,
                    truckPhotoPath = rTx.truckPhotoUrl,
                    syncStatus = SyncStatus.SYNCED,
                    remoteRecordId = rTx.remoteId,
                    lastSyncError = null,
                    rawOcrPlate = rTx.rawOcrPlate,
                    isSharedToWa = rTx.isSharedToWa,
                    updatedBy = rTx.updatedBy
                )
                val itemEntities = rTx.containers.map { rItem ->
                    ContainerItemEntity(
                        id = 0L,
                        clientItemId = rItem.clientItemId,
                        transactionId = 0L,
                        sequenceOrder = rItem.sequenceOrder,
                        containerNumber = rItem.containerNumber,
                        isoCode = rItem.isoCode,
                        sizeFeet = rItem.sizeFeet,
                        containerType = rItem.containerType,
                        loadStatus = rItem.loadStatus,
                        isIsoValid = rItem.isIsoValid,
                        containerPhotoPath = rItem.containerPhotoUrl,
                        remoteRecordId = rItem.remoteId,
                        rawOcrContainer = rItem.rawOcrContainer,
                        rawOcrIso = rItem.rawOcrIso
                    )
                }
                txEntity to itemEntities
            }
            dao.mergeRemoteShiftTransactions(activeShift.id, mapped)
            remoteList.size
        }
    }

    fun observeActiveShift(): Flow<ShiftSessionEntity?> = dao.observeActiveShift()

    fun observeTransactionsForShift(shiftId: Long): Flow<List<TransactionWithContainers>> =
        dao.observeTransactionsByShift(shiftId)

    fun observePendingSyncCount(): Flow<Int> = dao.observePendingSyncCount()

    suspend fun getTransaction(txId: Long): TransactionWithContainers? =
        dao.getTransactionWithContainers(txId)

    suspend fun getTransactionsForExport(shiftId: Long): List<TransactionWithContainers> =
        dao.getTransactionsForExport(shiftId)

    suspend fun getKnownFleetPlates(): Set<String> =
        dao.getRecentVerifiedPlates().toSet()

    suspend fun getLearnedContainerPrefixes(): Set<String> =
        dao.getRecentVerifiedContainers()
            .filter { it.length >= 4 }
            .map { it.substring(0, 4).uppercase() }
            .toSet()

    suspend fun ensureActiveShift(): ShiftSessionEntity {
        val current = dao.getActiveShift()
        if (current != null) return current

        val defaultShift = defaultShiftType()
        val shiftDate = defaultShiftDate()
        val officer = sessionPreferences.getCurrent().officerName.ifBlank { "Petugas Gerbang" }
        return switchShift(shiftDate, defaultShift, officer)
    }

    suspend fun switchShift(shiftDate: String, shiftType: String, officerName: String): ShiftSessionEntity {
        val cleanOfficer = officerName.trim().ifBlank { "Petugas Gerbang" }
        sessionPreferences.updateOfficerName(cleanOfficer)
        dao.deactivateAllShifts()
        val existing = dao.findShift(shiftDate, shiftType)
        val activated = if (existing != null) {
            dao.activateShift(existing.id, cleanOfficer)
            existing.copy(isActive = true, officerName = cleanOfficer)
        } else {
            val newShift = ShiftSessionEntity(
                shiftDate = shiftDate,
                shiftType = shiftType,
                officerName = cleanOfficer,
                isActive = true
            )
            val id = dao.insertShift(newShift)
            newShift.copy(id = id)
        }
        schedulePull(delayMs = 50L)
        return activated
    }

    suspend fun saveTransaction(
        existingTxId: Long?,
        existingClientTxId: String?,
        existingRemoteId: String?,
        existingCapturedAtMillis: Long?,
        rawOcrPlate: String? = null,
        licensePlate: String,
        direction: String,
        displayTimeMillis: Long,
        explicitShiftDate: String? = null,
        isSharedToWa: Boolean = false,
        truckPhotoPath: String,
        containers: List<ContainerDraft>
    ): TransactionWithContainers {
        val shift = ensureActiveShift()
        val officer = sessionPreferences.getCurrent().officerName.ifBlank { shift.officerName }
        val now = System.currentTimeMillis()
        val capturedMillis = existingCapturedAtMillis ?: now
        val effectiveShiftDate = explicitShiftDate
            ?.trim()
            ?.takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
            ?: resolveTransactionDate(
                shiftDate = shift.shiftDate,
                shiftType = shift.shiftType,
                capturedAtMillis = capturedMillis,
                displayTimeMillis = displayTimeMillis
            )
        val normalizedDisplayMillis = SyncApiService.parseDisplayTimeMillis(
            shiftDate = effectiveShiftDate,
            displayTime = SyncApiService.formatDisplayTime(displayTimeMillis),
            fallbackMillis = displayTimeMillis
        )

        val txEntity = GateTransactionEntity(
            id = existingTxId ?: 0L,
            clientTxId = existingClientTxId ?: UUID.randomUUID().toString(),
            shiftSessionId = shift.id,
            shiftDate = effectiveShiftDate,
            shiftType = shift.shiftType,
            officerName = officer,
            licensePlate = licensePlate.uppercase().replace(Regex("\\s+"), ""),
            direction = direction,
            capturedAtMillis = capturedMillis,
            displayTimeMillis = normalizedDisplayMillis,
            truckPhotoPath = truckPhotoPath,
            syncStatus = SyncStatus.PENDING,
            remoteRecordId = existingRemoteId,
            lastSyncError = null,
            rawOcrPlate = rawOcrPlate,
            isSharedToWa = isSharedToWa
        )

        val containerEntities = containers.mapIndexed { idx, draft ->
            ContainerItemEntity(
                clientItemId = draft.clientItemId,
                transactionId = 0L,
                sequenceOrder = idx + 1,
                containerNumber = draft.containerNumber.uppercase().replace(Regex("\\s+"), ""),
                isoCode = draft.isoCode.trim().uppercase().ifBlank { null },
                sizeFeet = draft.sizeFeet,
                containerType = draft.containerType.trim().uppercase().ifBlank { ContainerType.DRY },
                loadStatus = draft.loadStatus,
                isIsoValid = draft.isIsoValid,
                containerPhotoPath = draft.containerPhotoPath,
                remoteRecordId = draft.remoteRecordId,
                rawOcrContainer = draft.rawOcrContainer,
                rawOcrIso = draft.rawOcrIso
            )
        }

        val savedId = dao.saveTransactionWithContainers(txEntity, containerEntities)
        triggerSyncNow()
        return dao.getTransactionWithContainers(savedId)
            ?: TransactionWithContainers(txEntity.copy(id = savedId), containerEntities)
    }

    /**
     * Deletes a transaction locally (Room DB + private photos) and also deletes it on PocketBase
     * when synced and authenticated. Returns true if remote deletion succeeded or wasn't needed.
     */
    suspend fun deleteTransaction(txId: Long): Boolean {
        val existing = dao.getTransactionWithContainers(txId)
        var remoteDeletedOrNotNeeded = true

        if (existing != null) {
            val remoteId = existing.transaction.remoteRecordId
            val session = sessionPreferences.getCurrent()
            if (!remoteId.isNullOrBlank() && session.isAuthenticated && session.normalizedServerUrl.isNotBlank()) {
                val res = syncApiService.deleteGateTransaction(
                    serverUrl = session.normalizedServerUrl,
                    authToken = session.authToken,
                    remoteRecordId = remoteId
                )
                remoteDeletedOrNotNeeded = res.isSuccess
            }

            photoStorage.deletePhotoIfExists(existing.transaction.truckPhotoPath)
            existing.containers.forEach { item ->
                photoStorage.deletePhotoIfExists(item.containerPhotoPath)
            }
        }

        dao.deleteTransaction(txId)
        return remoteDeletedOrNotNeeded
    }

    /**
     * Marks one or more transactions as sent/unsent to WhatsApp locally and syncs the flag
     * to PocketBase so status stays consistent across devices and real-time refreshes.
     */
    suspend fun setTransactionsWaShared(txIds: List<Long>, shared: Boolean) {
        if (txIds.isEmpty()) return
        dao.updateTransactionsWaShared(txIds, shared)

        val session = sessionPreferences.getCurrent()
        var needsRetrySync = false
        for (txId in txIds) {
            val tx = dao.getTransactionWithContainers(txId)?.transaction ?: continue
            val remoteId = tx.remoteRecordId
            if (!remoteId.isNullOrBlank() && session.isAuthenticated && session.normalizedServerUrl.isNotBlank()) {
                val res = syncApiService.updateTransactionWaShared(
                    serverUrl = session.normalizedServerUrl,
                    authToken = session.authToken,
                    remoteRecordId = remoteId,
                    isShared = shared
                )
                if (res.isFailure) {
                    dao.updateTransactionWaSharedWithSync(txId, shared, SyncStatus.PENDING)
                    needsRetrySync = true
                }
            }
        }
        if (needsRetrySync) {
            triggerSyncNow()
        }
    }

    suspend fun login(serverUrl: String, email: String, password: String): Result<LoginResult> {
        val result = syncApiService.loginWithPassword(serverUrl, email, password)
        result.onSuccess { login ->
            sessionPreferences.saveLoginSession(
                serverUrl = serverUrl,
                authToken = login.token,
                userId = login.userId,
                userEmail = login.email,
                officerName = login.name,
                userRole = login.role,
                androidSessionId = login.activeAndroidSession
            )
            sessionPreferences.setLastAuthRefreshMillis(System.currentTimeMillis())
            _sessionExpired.value = false
            _loginAlert.value = null
            dao.updateActiveShiftOfficerName(login.name)
            if (!login.role.equals("guest", ignoreCase = true)) {
                triggerSyncNow()
            }
            startRealtime()
        }
        return result
    }

    /**
     * Silently extends the PocketBase auth token (sliding 30-day session) when active.
     * Also enforces officer/planner single-session Android policy if another phone logged in while offline.
     * Only flags sessionExpired on genuine HTTP 401 (never when offline).
     */
    suspend fun refreshSessionIfNeeded(force: Boolean = false): Result<Boolean> = refreshMutex.withLock {
        val session = sessionPreferences.getCurrent()
        if (!session.isAuthenticated || session.normalizedServerUrl.isBlank()) {
            _sessionExpired.value = false
            return Result.success(false)
        }
        val now = System.currentTimeMillis()
        val last = sessionPreferences.getLastAuthRefreshMillis()
        if (!force && last > 0L && now - last < AUTH_REFRESH_INTERVAL_MS) {
            return Result.success(false)
        }
        val res = syncApiService.refreshAuthToken(session.normalizedServerUrl, session.authToken)
        res.fold(
            onSuccess = { refreshed ->
                val effectiveRole = refreshed.role.ifBlank { session.userRole }.lowercase()
                val singleSessionApplies = effectiveRole == "officer" || effectiveRole == "planner"
                if (
                    singleSessionApplies &&
                    session.androidSessionId.isNotBlank() &&
                    refreshed.activeAndroidSession.isNotBlank() &&
                    refreshed.activeAndroidSession != session.androidSessionId
                ) {
                    stopRealtime()
                    sessionPreferences.logout()
                    _sessionExpired.value = false
                    _loginAlert.value = LoginAlertInfo(
                        deviceLabel = "Perangkat Android lain",
                        ipAddress = "-",
                        clientType = "android",
                        wasKicked = true,
                        message = "Akun Anda sudah masuk di perangkat Android lain. Perangkat ini otomatis keluar."
                    )
                    return@fold Result.success(false)
                }

                val tokenChanged = refreshed.token != session.authToken
                sessionPreferences.saveLoginSession(
                    serverUrl = session.normalizedServerUrl,
                    authToken = refreshed.token,
                    userId = refreshed.userId.ifBlank { session.userId },
                    userEmail = refreshed.email.ifBlank { session.userEmail },
                    officerName = refreshed.name.ifBlank { session.officerName },
                    userRole = refreshed.role.ifBlank { session.userRole },
                    androidSessionId = session.androidSessionId.ifBlank { refreshed.activeAndroidSession }
                )
                sessionPreferences.setLastAuthRefreshMillis(System.currentTimeMillis())
                _sessionExpired.value = false
                if (tokenChanged) {
                    startRealtime()
                }
                Result.success(true)
            },
            onFailure = { err ->
                if (err is UnauthorizedSessionException) {
                    _sessionExpired.value = true
                }
                Result.failure(err)
            }
        )
    }

    suspend fun downloadPhotoForOcr(photoUrl: String, targetFile: File): Boolean {
        val token = sessionPreferences.getCurrent().authToken
        return syncApiService.downloadPhotoToFile(photoUrl, token, targetFile)
    }

    suspend fun getSyncedLocalPhotoCacheStats(): LocalPhotoCacheStats = withContext(Dispatchers.IO) {
        val synced = dao.getAllSyncedTransactions()
        val seenPaths = HashSet<String>()
        var count = 0
        var totalBytes = 0L

        fun inspect(path: String) {
            if (path.isBlank() || SyncApiService.isRemotePhotoUrl(path)) return
            if (!seenPaths.add(path)) return
            val f = File(path)
            if (f.exists() && f.isFile) {
                count++
                totalBytes += f.length()
            }
        }

        for (txWith in synced) {
            inspect(txWith.transaction.truckPhotoPath)
            for (c in txWith.containers) {
                inspect(c.containerPhotoPath)
            }
        }
        LocalPhotoCacheStats(fileCount = count, totalBytes = totalBytes)
    }

    /**
     * Deletes local photo files ONLY for transactions already SYNCED to the server.
     * Never deletes photos for PENDING/FAILED offline records.
     */
    suspend fun cleanupSyncedLocalPhotos(
        retentionDays: Int = DEFAULT_PHOTO_RETENTION_DAYS,
        forceAllSynced: Boolean = false
    ): Int = withContext(Dispatchers.IO) {
        val targets = if (forceAllSynced) {
            dao.getAllSyncedTransactions()
        } else {
            val cutoff = System.currentTimeMillis() - retentionDays.toLong() * 24L * 3600L * 1000L
            dao.getSyncedTransactionsOlderThan(cutoff)
        }

        var deletedCount = 0
        for (txWith in targets) {
            val tx = txWith.transaction
            if (tx.syncStatus != SyncStatus.SYNCED || tx.remoteRecordId.isNullOrBlank()) continue

            val truckPath = tx.truckPhotoPath
            if (truckPath.isNotBlank() && !SyncApiService.isRemotePhotoUrl(truckPath)) {
                val f = File(truckPath)
                if (f.exists() && f.delete()) {
                    deletedCount++
                }
                dao.updateTransactionPhotoPath(tx.id, "")
            }

            for (c in txWith.containers) {
                val cPath = c.containerPhotoPath
                if (cPath.isNotBlank() && !SyncApiService.isRemotePhotoUrl(cPath)) {
                    val f = File(cPath)
                    if (f.exists() && f.delete()) {
                        deletedCount++
                    }
                    dao.updateContainerPhotoPath(c.id, "")
                }
            }
        }

        if (deletedCount > 0 && sessionPreferences.getCurrent().isAuthenticated) {
            schedulePull(delayMs = 100L)
        }
        deletedCount
    }

    suspend fun runDailyPhotoCleanupIfNeeded() {
        val now = System.currentTimeMillis()
        val last = sessionPreferences.getLastPhotoCleanupMillis()
        if (last > 0L && now - last < 24L * 3600L * 1000L) return
        sessionPreferences.setLastPhotoCleanupMillis(now)
        runCatching {
            cleanupSyncedLocalPhotos(retentionDays = DEFAULT_PHOTO_RETENTION_DAYS, forceAllSynced = false)
        }
    }

    suspend fun updateAccountCredentials(
        currentPassword: String,
        newEmail: String,
        newPassword: String,
        newName: String
    ): Result<LoginResult> {
        val session = sessionPreferences.getCurrent()
        if (!session.isAuthenticated || session.normalizedServerUrl.isBlank()) {
            return Result.failure(IllegalStateException("Harus masuk ke server terlebih dahulu."))
        }
        val result = syncApiService.updateAccountCredentials(
            serverUrl = session.normalizedServerUrl,
            authToken = session.authToken,
            currentPassword = currentPassword,
            newEmail = newEmail,
            newPassword = newPassword,
            newName = newName
        )
        result.onSuccess { updated ->
            sessionPreferences.saveLoginSession(
                serverUrl = session.normalizedServerUrl,
                authToken = updated.token,
                userEmail = updated.email,
                officerName = updated.name,
                userRole = updated.role
            )
            dao.updateActiveShiftOfficerName(updated.name)
            startRealtime()
        }
        return result
    }

    suspend fun enableOfflineMode(officerName: String, serverUrl: String) {
        val cleanName = officerName.trim().ifBlank { "Petugas Gerbang" }
        stopRealtime()
        sessionPreferences.enableOfflineMode(cleanName, serverUrl)
        dao.updateActiveShiftOfficerName(cleanName)
    }

    suspend fun fetchJadwalShift(
        weekOffset: Int = 0,
        forceRefresh: Boolean = false
    ): Result<JadwalShiftResponse> {
        val session = sessionPreferences.getCurrent()
        if (!session.isAuthenticated || session.normalizedServerUrl.isBlank()) {
            return Result.failure(IllegalStateException("Masuk akun terlebih dahulu untuk melihat jadwal."))
        }
        return syncApiService.fetchJadwalShift(
            serverUrl = session.normalizedServerUrl,
            authToken = session.authToken,
            weekOffset = weekOffset,
            officerName = session.officerName,
            forceRefresh = forceRefresh
        ).onSuccess { data ->
            if (data.userRole.isNotBlank()) {
                sessionPreferences.updateUserRole(data.userRole)
            }
        }
    }

    /**
     * Automatically rolls over to the current shift (08:00 PAGI / 20:00 MALAM) when:
     * - The user did not intentionally browse to a historical/other shift in this session, AND
     * - The active shift has ended AND either has 0 records (immediate switch) or ended >= 1 hour ago
     *   (>= 09:00 / >= 21:00 wrap-up grace).
     */
    suspend fun autoSwitchShiftIfRolloverDue(
        userManuallyBrowsed: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): ShiftSessionEntity? {
        if (userManuallyBrowsed) return null
        val current = ensureActiveShift()
        val currentCount = dao.getTransactionsWithContainersByShift(current.id).size
        if (!shouldAutoRolloverShift(current.shiftDate, current.shiftType, currentCount, nowMillis)) {
            return null
        }
        val targetDate = defaultShiftDate(nowMillis)
        val targetType = defaultShiftType(nowMillis)
        val officer = sessionPreferences.getCurrent().officerName.ifBlank { current.officerName }
        return switchShift(targetDate, targetType, officer)
    }

    /**
     * Auto-aligns the active shift to match the officer's official schedule on jadwalbsi.rilah.site
     * only when the currently active shift is on today's date and has no local records yet
     * (never hijacks a historical shift the officer intentionally opened).
     */
    suspend fun autoAlignShiftFromJadwal(jadwal: JadwalShiftResponse): Boolean {
        val entry = jadwal.activeEntry ?: jadwal.todayEntry ?: return false
        if (entry.shiftType != ShiftType.PAGI && entry.shiftType != ShiftType.MALAM) return false

        val current = ensureActiveShift()
        val isOnCurrentOperationalDay = current.shiftDate == jadwal.activeShiftDate ||
            current.shiftDate == jadwal.today
        if (!isOnCurrentOperationalDay) return false
        if (current.shiftDate == entry.tanggal && current.shiftType == entry.shiftType) return false

        val currentCount = dao.getTransactionsWithContainersByShift(current.id).size
        if (currentCount > 0) return false

        val officer = sessionPreferences.getCurrent().officerName.ifBlank { current.officerName }
        switchShift(entry.tanggal, entry.shiftType, officer)
        return true
    }

    fun logout() {
        stopRealtime()
        _sessionExpired.value = false
        sessionPreferences.logout()
    }

    fun triggerSyncNow() {
        val session = sessionPreferences.getCurrent()
        if (session.isAuthenticated && !session.isGuest) {
            TransactionSyncWorker.enqueue(context)
        }
    }

    companion object {
        private const val AUTH_REFRESH_INTERVAL_MS = 6L * 3600L * 1000L
        const val ROLLOVER_GRACE_MS = 60L * 60L * 1000L
        const val DEFAULT_PHOTO_RETENTION_DAYS = 30
        fun todayDateString(): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        }

        /**
         * Returns the end timestamp (local time) of the given shift:
         * - PAGI on D ends at D 20:00:00
         * - MALAM on D ends at (D+1) 08:00:00
         */
        fun shiftEndMillis(shiftDate: String, shiftType: String): Long? {
            val parts = shiftDate.split("-")
            if (parts.size != 3) return null
            val year = parts[0].toIntOrNull() ?: return null
            val month = parts[1].toIntOrNull() ?: return null
            val day = parts[2].toIntOrNull() ?: return null
            val cal = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (shiftType == ShiftType.PAGI) {
                    set(Calendar.HOUR_OF_DAY, 20)
                } else {
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, 8)
                }
            }
            return cal.timeInMillis
        }

        /**
         * Decides whether an opened shift should auto-rollover to the current operational shift:
         * - Never rolls over if already on the current shift.
         * - Never rolls over a future shift that has not ended yet.
         * - If the shift has ended and has 0 records -> rollover immediately (08:00 / 20:00).
         * - If the shift has ended and has >= 1 records -> rollover after 1 hour wrap-up grace
         *   (>= 09:00 / >= 21:00 or any older date).
         */
        fun shouldAutoRolloverShift(
            shiftDate: String,
            shiftType: String,
            txCount: Int,
            nowMillis: Long = System.currentTimeMillis()
        ): Boolean {
            val targetDate = defaultShiftDate(nowMillis)
            val targetType = defaultShiftType(nowMillis)
            if (shiftDate == targetDate && shiftType == targetType) return false

            val endMs = shiftEndMillis(shiftDate, shiftType) ?: return false
            if (nowMillis < endMs) return false
            if (txCount == 0) return true
            return nowMillis >= endMs + ROLLOVER_GRACE_MS
        }

        /**
         * Two-shift schedule:
         * - PAGI : 08:00 - 20:00 (hours 08..19)
         * - MALAM: 20:00 - 08:00 (hours 20..23 and 00..07 next day)
         */
        fun defaultShiftType(nowMillis: Long = System.currentTimeMillis()): String {
            val hour = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
            return if (hour in 8..19) ShiftType.PAGI else ShiftType.MALAM
        }

        /**
         * Between 00:00 and 07:59, the active MALAM shift started on the previous calendar day.
         */
        fun defaultShiftDate(nowMillis: Long = System.currentTimeMillis()): String {
            val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            if (cal.get(Calendar.HOUR_OF_DAY) < 8) {
                cal.add(Calendar.DAY_OF_YEAR, -1)
            }
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        }

        /**
         * Resolves the real calendar date of a transaction under 08:00-20:00 / 20:00-08:00 shifts:
         * - Shift PAGI (08:00-20:00): belongs to shiftDate.
         * - Shift MALAM (20:00-08:00):
         *   - Pre-midnight display time (20:00..23:59): belongs to the evening start date
         *     (if shiftDate was created after midnight on D+1, steps back to D).
         *   - Post-midnight display time (00:00..07:59): belongs to the morning end date
         *     (if shiftDate is the evening start date D, advances to D+1).
         */
        fun resolveTransactionDate(
            shiftDate: String,
            shiftType: String,
            capturedAtMillis: Long,
            displayTimeMillis: Long
        ): String {
            if (shiftType != ShiftType.MALAM) return shiftDate
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val baseDate = runCatching { sdf.parse(shiftDate) }.getOrNull() ?: return shiftDate

            val capCal = Calendar.getInstance().apply { timeInMillis = capturedAtMillis }
            val capDateStr = sdf.format(capCal.time)
            val capHour = capCal.get(Calendar.HOUR_OF_DAY)
            val dispHour = Calendar.getInstance().apply { timeInMillis = displayTimeMillis }.get(Calendar.HOUR_OF_DAY)

            val dayOffset = when {
                dispHour >= 20 && capHour < 8 && shiftDate == capDateStr -> -1
                dispHour < 8 && (shiftDate < capDateStr || capHour >= 20) -> 1
                else -> 0
            }
            if (dayOffset == 0) return shiftDate

            val cal = Calendar.getInstance().apply {
                time = baseDate
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            return sdf.format(cal.time)
        }

        fun shiftLabel(shiftType: String): String =
            if (shiftType == ShiftType.PAGI) "PAGI (08:00-20:00)" else "MALAM (20:00-08:00)"

        fun addDays(ymd: String, deltaDays: Int): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed = runCatching { sdf.parse(ymd) }.getOrNull() ?: return ymd
            val cal = Calendar.getInstance().apply {
                time = parsed
                add(Calendar.DAY_OF_YEAR, deltaDays)
            }
            return sdf.format(cal.time)
        }
    }
}
