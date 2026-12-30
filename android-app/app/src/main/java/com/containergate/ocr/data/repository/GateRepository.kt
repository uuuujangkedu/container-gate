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
import com.containergate.ocr.data.remote.LoginResult
import com.containergate.ocr.data.remote.SyncApiService
import com.containergate.ocr.media.PrivatePhotoStorage
import com.containergate.ocr.worker.TransactionSyncWorker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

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
    val sessionFlow: StateFlow<UserSessionState> = sessionPreferences.session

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

        val today = todayDateString()
        val defaultShift = defaultShiftType()
        val officer = sessionPreferences.getCurrent().officerName.ifBlank { "Petugas Gerbang" }
        return switchShift(today, defaultShift, officer)
    }

    suspend fun switchShift(shiftDate: String, shiftType: String, officerName: String): ShiftSessionEntity {
        val cleanOfficer = officerName.trim().ifBlank { "Petugas Gerbang" }
        sessionPreferences.updateOfficerName(cleanOfficer)
        dao.deactivateAllShifts()
        val existing = dao.findShift(shiftDate, shiftType)
        return if (existing != null) {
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
        truckPhotoPath: String,
        containers: List<ContainerDraft>
    ): TransactionWithContainers {
        val shift = ensureActiveShift()
        val officer = sessionPreferences.getCurrent().officerName.ifBlank { shift.officerName }
        val now = System.currentTimeMillis()
        val capturedMillis = existingCapturedAtMillis ?: now
        val effectiveShiftDate = resolveTransactionDate(
            shiftDate = shift.shiftDate,
            shiftType = shift.shiftType,
            capturedAtMillis = capturedMillis,
            displayTimeMillis = displayTimeMillis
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
            displayTimeMillis = displayTimeMillis,
            truckPhotoPath = truckPhotoPath,
            syncStatus = SyncStatus.PENDING,
            remoteRecordId = existingRemoteId,
            lastSyncError = null,
            rawOcrPlate = rawOcrPlate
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

    suspend fun login(serverUrl: String, email: String, password: String): Result<LoginResult> {
        val result = syncApiService.loginWithPassword(serverUrl, email, password)
        result.onSuccess { login ->
            sessionPreferences.saveLoginSession(
                serverUrl = serverUrl,
                authToken = login.token,
                userEmail = login.email,
                officerName = login.name,
                userRole = login.role
            )
            triggerSyncNow()
        }
        return result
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
        }
        return result
    }

    fun enableOfflineMode(officerName: String, serverUrl: String) {
        sessionPreferences.enableOfflineMode(officerName, serverUrl)
    }

    fun logout() {
        sessionPreferences.logout()
    }

    fun triggerSyncNow() {
        if (sessionPreferences.getCurrent().isAuthenticated) {
            TransactionSyncWorker.enqueue(context)
        }
    }

    companion object {
        fun todayDateString(): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        }

        fun defaultShiftType(): String {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            return if (hour in 7..18) ShiftType.PAGI else ShiftType.MALAM
        }

        /**
         * Resolves the calendar date of a transaction during Shift MALAM:
         * - If captured after midnight (00:00..06:59) and display_time is pre-midnight (19:00..23:59),
         *   the transaction belongs to the previous calendar day (shiftDate - 1 day).
         * - If captured in the evening (19:00..23:59) and display_time is post-midnight (00:00..06:59),
         *   the transaction belongs to the next calendar day (shiftDate + 1 day).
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

            val capHour = Calendar.getInstance().apply { timeInMillis = capturedAtMillis }.get(Calendar.HOUR_OF_DAY)
            val dispHour = Calendar.getInstance().apply { timeInMillis = displayTimeMillis }.get(Calendar.HOUR_OF_DAY)

            val dayOffset = when {
                capHour < 7 && dispHour >= 19 -> -1
                capHour >= 19 && dispHour < 7 -> 1
                else -> 0
            }
            if (dayOffset == 0) return shiftDate

            val cal = Calendar.getInstance().apply {
                time = baseDate
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            return sdf.format(cal.time)
        }
    }
}
