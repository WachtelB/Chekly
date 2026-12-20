package com.nordix.chekly.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ReceiptEntity::class, ReceiptItemEntity::class, HistorySyncEntity::class,
        PendingReceiptChangeEntity::class, ReceiptDeletionEntity::class
    ],
    version = 6
)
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

internal val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE pending_receipt_changes (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                receiptId TEXT NOT NULL,
                payload TEXT NOT NULL,
                isCreation INTEGER NOT NULL,
                conflicted INTEGER NOT NULL,
                FOREIGN KEY(receiptId) REFERENCES receipts(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX index_pending_receipt_changes_receiptId ON pending_receipt_changes(receiptId)")
    }
}

internal val MIGRATION_3_6 = addReceiptDeletions(3)
internal val MIGRATION_4_6 = addReceiptDeletions(4)
internal val MIGRATION_5_6 = addReceiptDeletions(5)

private fun addReceiptDeletions(fromVersion: Int) = object : Migration(fromVersion, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS receipt_deletions (
                receiptId TEXT PRIMARY KEY NOT NULL,
                year INTEGER NOT NULL,
                monthIndex INTEGER NOT NULL,
                pending INTEGER NOT NULL
            )""".trimIndent()
        )
    }
}
