package com.containergate.ocr.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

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

    // Containers
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContainers(items: List<ContainerItemEntity>)

    @Query("DELETE FROM container_items WHERE transactionId = :txId")
    suspend fun deleteContainersForTransaction(txId: Long)

    @Query("UPDATE container_items SET remoteRecordId = :remoteId WHERE id = :itemId")
    suspend fun updateContainerRemoteId(itemId: Long, remoteId: String)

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
}
