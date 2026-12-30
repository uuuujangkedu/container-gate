package com.containergate.ocr.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.containergate.ocr.ContainerGateApp
import com.containergate.ocr.data.local.SyncStatus
import java.util.concurrent.TimeUnit

class TransactionSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as ContainerGateApp
        val container = app.container
        val session = container.sessionPreferences.getCurrent()

        if (!session.isAuthenticated || session.normalizedServerUrl.isBlank()) {
            return Result.success()
        }

        val pendingList = container.gateDao.getPendingTransactions()
        if (pendingList.isEmpty()) {
            return Result.success()
        }

        var hadTransientFailure = false

        for (txWithContainers in pendingList) {
            val tx = txWithContainers.transaction
            try {
                val remoteTxId = container.syncApiService.upsertGateTransaction(
                    serverUrl = session.normalizedServerUrl,
                    authToken = session.authToken,
                    tx = tx
                )

                for (item in txWithContainers.sortedContainers) {
                    val remoteItemId = container.syncApiService.upsertContainerItem(
                        serverUrl = session.normalizedServerUrl,
                        authToken = session.authToken,
                        remoteTransactionId = remoteTxId,
                        item = item
                    )
                    container.gateDao.updateContainerRemoteId(item.id, remoteItemId)
                }

                container.gateDao.updateTransactionSyncState(
                    txId = tx.id,
                    status = SyncStatus.SYNCED,
                    remoteId = remoteTxId,
                    error = null
                )
            } catch (e: Exception) {
                hadTransientFailure = true
                container.gateDao.updateTransactionSyncState(
                    txId = tx.id,
                    status = SyncStatus.FAILED,
                    remoteId = tx.remoteRecordId,
                    error = e.message ?: "Sinkronisasi gagal"
                )
            }
        }

        return if (hadTransientFailure) Result.retry() else Result.success()
    }

    companion object {
        private const val UNIQUE_SYNC_WORK = "containergate_pocketbase_sync"

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<TransactionSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_SYNC_WORK,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
