package com.containergate.ocr.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.io.File

@Dao
interface GateDao {

    // Shifts
    @Query("SELECT * FROM shift_sessions WHERE isActive = 1 ORDER BY id DESC LIMIT 1")
    fun observeActiveShift(): Flow<ShiftSessionEntity?>

    @Query("SELECT * FROM shift_sessions WHERE isActive = 1 ORDER BY id DESC LIMIT 1")
    suspend fun getActiveShift(): ShiftSessionEntity?

    @Query("SELECT * FROM shift_sessions WHERE shiftDate = :date AND shiftType = :type LIMIT 1")
    suspend fun findShift(date: String, type: String): ShiftSessionEntity?

    @Query("UPDATE shift_sessions SET isActive = 0")
    suspend fun deactivateAllShifts()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShift(shift: ShiftSessionEntity): Long

    @Query("UPDATE shift_sessions SET isActive = 1, officerName = :officerName WHERE id = :shiftId")
    suspend fun activateShift(shiftId: Long, officerName: String)

    @Query("UPDATE shift_sessions SET officerName = :officerName WHERE isActive = 1")
    suspend fun updateActiveShiftOfficerName(officerName: String)

    // Transactions
    @Transaction
    @Query("SELECT * FROM gate_transactions WHERE shiftSessionId = :shiftId ORDER BY displayTimeMillis DESC, id DESC")
    fun observeTransactionsByShift(shiftId: Long): Flow<List<TransactionWithContainers>>

    @Transaction
    @Query("SELECT * FROM gate_transactions ORDER BY displayTimeMillis DESC, id DESC")
    fun observeAllTransactions(): Flow<List<TransactionWithContainers>>

    @Transaction
    @Query("SELECT * FROM gate_transactions WHERE id = :txId LIMIT 1")
    suspend fun getTransactionWithContainers(txId: Long): TransactionWithContainers?

    @Transaction
    @Query("SELECT * FROM gate_transactions WHERE shiftSessionId = :shiftId")
    suspend fun getTransactionsWithContainersByShift(shiftId: Long): List<TransactionWithContainers>

    @Transaction
    @Query("SELECT * FROM gate_transactions WHERE clientTxId = :clientTxId LIMIT 1")
    suspend fun findTransactionByClientTxId(clientTxId: String): TransactionWithContainers?

    @Transaction
    @Query("SELECT * FROM gate_transactions WHERE remoteRecordId = :remoteId LIMIT 1")
    suspend fun findTransactionByRemoteId(remoteId: String): TransactionWithContainers?

    @Transaction
    @Query("SELECT * FROM gate_transactions WHERE shiftSessionId = :shiftId ORDER BY displayTimeMillis ASC, id ASC")
    suspend fun getTransactionsForExport(shiftId: Long): List<TransactionWithContainers>

    @Transaction
    @Query("SELECT * FROM gate_transactions WHERE syncStatus IN (:statuses) ORDER BY capturedAtMillis ASC")
    suspend fun getPendingTransactions(
        statuses: List<String> = listOf(SyncStatus.PENDING, SyncStatus.FAILED)
    ): List<TransactionWithContainers>

    @Query("SELECT COUNT(*) FROM gate_transactions WHERE syncStatus IN (:statuses)")
    fun observePendingSyncCount(
        statuses: List<String> = listOf(SyncStatus.PENDING, SyncStatus.FAILED)
    ): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(tx: GateTransactionEntity): Long

    @Update
    suspend fun updateTransaction(tx: GateTransactionEntity)

    @Query("DELETE FROM gate_transactions WHERE id = :txId")
    suspend fun deleteTransaction(txId: Long)

    @Query(
        "UPDATE gate_transactions SET syncStatus = :status, remoteRecordId = :remoteId, lastSyncError = :error WHERE id = :txId"
    )
    suspend fun updateTransactionSyncState(
        txId: Long,
        status: String,
        remoteId: String?,
        error: String?
    )

    @Query("UPDATE gate_transactions SET isSharedToWa = :shared WHERE id IN (:txIds)")
    suspend fun updateTransactionsWaShared(txIds: List<Long>, shared: Boolean)

    @Query("UPDATE gate_transactions SET isSharedToWa = :shared, syncStatus = :syncStatus WHERE id = :txId")
    suspend fun updateTransactionWaSharedWithSync(txId: Long, shared: Boolean, syncStatus: String)

    // Containers
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContainers(items: List<ContainerItemEntity>)

    @Query("DELETE FROM container_items WHERE transactionId = :txId")
    suspend fun deleteContainersForTransaction(txId: Long)

    @Query("UPDATE container_items SET remoteRecordId = :remoteId WHERE id = :itemId")
    suspend fun updateContainerRemoteId(itemId: Long, remoteId: String)

    // Local photo cache management (synced transactions only)
    @Transaction
    @Query("SELECT * FROM gate_transactions WHERE syncStatus = 'SYNCED' AND remoteRecordId IS NOT NULL")
    suspend fun getAllSyncedTransactions(): List<TransactionWithContainers>

    @Transaction
    @Query("SELECT * FROM gate_transactions WHERE syncStatus = 'SYNCED' AND remoteRecordId IS NOT NULL AND capturedAtMillis < :cutoffMillis")
    suspend fun getSyncedTransactionsOlderThan(cutoffMillis: Long): List<TransactionWithContainers>

    @Query("UPDATE gate_transactions SET truckPhotoPath = :photoPath WHERE id = :txId")
    suspend fun updateTransactionPhotoPath(txId: Long, photoPath: String)

    @Query("UPDATE container_items SET containerPhotoPath = :photoPath WHERE id = :itemId")
    suspend fun updateContainerPhotoPath(itemId: Long, photoPath: String)

    // On-device Fleet & Prefix Memory for ML adaptation
    @Query("SELECT DISTINCT licensePlate FROM gate_transactions WHERE licensePlate != '' ORDER BY id DESC LIMIT :limit")
    suspend fun getRecentVerifiedPlates(limit: Int = 300): List<String>

    @Query("SELECT DISTINCT containerNumber FROM container_items WHERE containerNumber != '' ORDER BY id DESC LIMIT :limit")
    suspend fun getRecentVerifiedContainers(limit: Int = 300): List<String>

    @Transaction
    suspend fun saveTransactionWithContainers(
        tx: GateTransactionEntity,
        containers: List<ContainerItemEntity>
    ): Long {
        val txId = if (tx.id == 0L) {
            insertTransaction(tx)
        } else {
            updateTransaction(tx)
            deleteContainersForTransaction(tx.id)
            tx.id
        }
        val mapped = containers.mapIndexed { idx, item ->
            item.copy(
                id = 0L,
                transactionId = txId,
                sequenceOrder = idx + 1
            )
        }
        insertContainers(mapped)
        return txId
    }

    /**
     * Atomically reconciles server records for a shift into Room without overwriting local
     * PENDING/FAILED records or losing local cached photo files.
     */
    @Transaction
    suspend fun mergeRemoteShiftTransactions(
        shiftId: Long,
        remoteEntries: List<Pair<GateTransactionEntity, List<ContainerItemEntity>>>
    ) {
        val localShiftList = getTransactionsWithContainersByShift(shiftId)
        val remoteIdsInShift = remoteEntries.mapNotNull { it.first.remoteRecordId }.toSet()

        for ((remoteTx, remoteItems) in remoteEntries) {
            val existing = findTransactionByClientTxId(remoteTx.clientTxId)
                ?: remoteTx.remoteRecordId?.let { findTransactionByRemoteId(it) }

            if (existing != null) {
                if (existing.transaction.syncStatus != SyncStatus.SYNCED) {
                    // Never clobber local unsynced edits or newly captured scans
                    continue
                }
                val preservedTruckPhoto = pickPreferredPhotoPath(
                    localPath = existing.transaction.truckPhotoPath,
                    remotePath = remoteTx.truckPhotoPath
                )
                val updatedTx = remoteTx.copy(
                    id = existing.transaction.id,
                    shiftSessionId = shiftId,
                    truckPhotoPath = preservedTruckPhoto,
                    syncStatus = SyncStatus.SYNCED,
                    lastSyncError = null
                )
                updateTransaction(updatedTx)

                if (remoteItems.isNotEmpty() || existing.containers.isEmpty()) {
                    val existingByClientId = existing.containers.associateBy { it.clientItemId }
                    val existingByRemoteId = existing.containers
                        .mapNotNull { item -> item.remoteRecordId?.let { it to item } }
                        .toMap()

                    deleteContainersForTransaction(existing.transaction.id)
                    if (remoteItems.isNotEmpty()) {
                        val mergedItems = remoteItems.mapIndexed { idx, item ->
                            val prev = existingByClientId[item.clientItemId]
                                ?: item.remoteRecordId?.let { existingByRemoteId[it] }
                            item.copy(
                                id = 0L,
                                transactionId = existing.transaction.id,
                                sequenceOrder = idx + 1,
                                containerPhotoPath = pickPreferredPhotoPath(
                                    localPath = prev?.containerPhotoPath,
                                    remotePath = item.containerPhotoPath
                                )
                            )
                        }
                        insertContainers(mergedItems)
                    }
                }
            } else {
                val newTxId = insertTransaction(
                    remoteTx.copy(
                        id = 0L,
                        shiftSessionId = shiftId,
                        syncStatus = SyncStatus.SYNCED,
                        lastSyncError = null
                    )
                )
                if (remoteItems.isNotEmpty()) {
                    val mapped = remoteItems.mapIndexed { idx, item ->
                        item.copy(
                            id = 0L,
                            transactionId = newTxId,
                            sequenceOrder = idx + 1
                        )
                    }
                    insertContainers(mapped)
                }
            }
        }

        // Remove synced records in this shift that were deleted on the server (or moved off-shift)
        for (local in localShiftList) {
            val remoteId = local.transaction.remoteRecordId
            if (
                local.transaction.syncStatus == SyncStatus.SYNCED &&
                !remoteId.isNullOrBlank() &&
                remoteId !in remoteIdsInShift
            ) {
                deleteTransaction(local.transaction.id)
            }
        }
    }

    private fun pickPreferredPhotoPath(localPath: String?, remotePath: String): String {
        if (!localPath.isNullOrBlank() && !localPath.startsWith("http", ignoreCase = true)) {
            if (File(localPath).exists()) {
                return localPath
            }
        }
        return remotePath
    }
}
