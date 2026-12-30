package com.containergate.ocr.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ShiftSessionEntity::class,
        GateTransactionEntity::class,
        ContainerItemEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class GateDatabase : RoomDatabase() {
    abstract fun gateDao(): GateDao

    companion object {
        @Volatile
        private var INSTANCE: GateDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE container_items ADD COLUMN containerType TEXT NOT NULL DEFAULT 'DRY'"
                )
            }
        }

        fun getInstance(context: Context): GateDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GateDatabase::class.java,
                    "containergate.db"
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }
        }
    }
}
