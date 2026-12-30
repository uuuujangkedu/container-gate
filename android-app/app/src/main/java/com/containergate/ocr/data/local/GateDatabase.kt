package com.containergate.ocr.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ShiftSessionEntity::class,
        GateTransactionEntity::class,
        ContainerItemEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class GateDatabase : RoomDatabase() {
    abstract fun gateDao(): GateDao

    companion object {
        @Volatile
        private var INSTANCE: GateDatabase? = null

        fun getInstance(context: Context): GateDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GateDatabase::class.java,
                    "containergate.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
