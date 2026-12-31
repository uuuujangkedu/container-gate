package com.containergate.ocr.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

object ShiftType {
    const val PAGI = "PAGI"
    const val MALAM = "MALAM"
}

object DirectionType {
    const val IN = "IN"
    const val OUT = "OUT"
}

object ContainerSize {
    const val FT_20 = "20'"
    const val FT_40 = "40'"
}

object ContainerType {
    const val DRY = "DRY"
    const val HC = "HC"
    const val RFR = "RFR"
    const val OT = "OT"
    const val FR = "FR"
    const val TNK = "TNK"

    val ALL = listOf(DRY, HC, RFR, OT, FR, TNK)
}

object LoadStatus {
    const val FL = "FL"
    const val MT = "MT"
}

object SyncStatus {
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
    const val FAILED = "FAILED"
}

@Entity(
    tableName = "shift_sessions",
    indices = [Index(value = ["shiftDate", "shiftType"], unique = true)]
)
data class ShiftSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val shiftDate: String,
    val shiftType: String,
    val officerName: String,
    val isActive: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "gate_transactions",
    foreignKeys = [
        ForeignKey(
            entity = ShiftSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["shiftSessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["shiftSessionId"]),
        Index(value = ["clientTxId"], unique = true)
    ]
)
data class GateTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientTxId: String,
    val shiftSessionId: Long,
    val shiftDate: String,
    val shiftType: String,
    val officerName: String,
    val licensePlate: String,
    val direction: String,
    val capturedAtMillis: Long,
    val displayTimeMillis: Long,
    val truckPhotoPath: String,
    val syncStatus: String = SyncStatus.PENDING,
    val remoteRecordId: String? = null,
    val lastSyncError: String? = null,
    val rawOcrPlate: String? = null,
    val isSharedToWa: Boolean = false,
    val updatedBy: String? = null
)

@Entity(
    tableName = "container_items",
    foreignKeys = [
        ForeignKey(
            entity = GateTransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["transactionId"]),
        Index(value = ["clientItemId"], unique = true)
    ]
)
data class ContainerItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientItemId: String,
    val transactionId: Long,
    val sequenceOrder: Int,
    val containerNumber: String,
    val isoCode: String?,
    val sizeFeet: String,
    val containerType: String = ContainerType.DRY,
    val loadStatus: String,
    val isIsoValid: Boolean,
    val containerPhotoPath: String,
    val remoteRecordId: String? = null,
    val rawOcrContainer: String? = null,
    val rawOcrIso: String? = null
)

data class TransactionWithContainers(
    @Embedded val transaction: GateTransactionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "transactionId"
    )
    val containers: List<ContainerItemEntity>
) {
    val sortedContainers: List<ContainerItemEntity>
        get() = containers.sortedBy { it.sequenceOrder }
}
