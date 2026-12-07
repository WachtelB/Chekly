package com.nordix.chekly.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [ReceiptEntity::class, ReceiptItemEntity::class, HistorySyncEntity::class], version = 2)
internal abstract class ReceiptDatabase : RoomDatabase() {
    abstract fun receiptDao(): ReceiptDao
}

internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL(
            """CREATE TABLE IF NOT EXISTS history_sync (
                year INTEGER NOT NULL,
                monthIndex INTEGER NOT NULL,
                category TEXT NOT NULL,
                sortOrder TEXT NOT NULL,
                syncedAtMillis INTEGER NOT NULL,
                invalidated INTEGER NOT NULL,
                hasAnyInPeriod INTEGER NOT NULL,
                totalSpentRub INTEGER NOT NULL,
                nextCursor TEXT,
                PRIMARY KEY (year, monthIndex, category, sortOrder)
            )""".trimIndent()
        )
    }
}
