package com.nordix.chekly.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.nordix.chekly.data.local.dao.ReceiptDao
import com.nordix.chekly.data.local.dao.ReceiptSyncRunDao
import com.nordix.chekly.data.local.entity.HistorySyncEntity
import com.nordix.chekly.data.local.entity.PendingReceiptChangeEntity
import com.nordix.chekly.data.local.entity.ReceiptDeletionEntity
import com.nordix.chekly.data.local.entity.ReceiptEntity
import com.nordix.chekly.data.local.entity.ReceiptItemEntity
import com.nordix.chekly.data.local.entity.ReceiptSyncRunEntity

@Database(
    entities = [
        ReceiptEntity::class,
        ReceiptItemEntity::class,
        HistorySyncEntity::class,
        PendingReceiptChangeEntity::class,
        ReceiptSyncRunEntity::class,
        ReceiptDeletionEntity::class
    ],
    version = 7
)
internal abstract class ReceiptDatabase : RoomDatabase() {
    abstract fun receiptDao(): ReceiptDao
    abstract fun receiptSyncRunDao(): ReceiptSyncRunDao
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

internal val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE receipt_sync_runs (
                workId TEXT PRIMARY KEY NOT NULL,
                monthIndex INTEGER NOT NULL,
                year INTEGER NOT NULL,
                requestedAtMillis INTEGER NOT NULL,
                stage TEXT NOT NULL,
                attempt INTEGER NOT NULL,
                failure TEXT
            )""".trimIndent()
        )
    }
}

internal val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE receipt_sync_runs ADD COLUMN budgetSpentRub INTEGER")
        db.execSQL("ALTER TABLE receipt_sync_runs ADD COLUMN budgetLimitRub INTEGER")
    }
}

internal val MIGRATION_4_7 = mergeReceiptTables(4)
internal val MIGRATION_5_7 = mergeReceiptTables(5)
internal val MIGRATION_6_7 = mergeReceiptTables(6)

private fun mergeReceiptTables(fromVersion: Int): Migration = object : Migration(fromVersion, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS receipt_deletions (
                receiptId TEXT PRIMARY KEY NOT NULL,
                year INTEGER NOT NULL,
                monthIndex INTEGER NOT NULL,
                pending INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS receipt_sync_runs (
                workId TEXT PRIMARY KEY NOT NULL,
                monthIndex INTEGER NOT NULL,
                year INTEGER NOT NULL,
                requestedAtMillis INTEGER NOT NULL,
                stage TEXT NOT NULL,
                attempt INTEGER NOT NULL,
                failure TEXT,
                budgetSpentRub INTEGER,
                budgetLimitRub INTEGER
            )""".trimIndent()
        )
        val columns = db.query("PRAGMA table_info(receipt_sync_runs)").use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(nameIndex))
            }
        }
        if ("budgetSpentRub" !in columns) {
            db.execSQL("ALTER TABLE receipt_sync_runs ADD COLUMN budgetSpentRub INTEGER")
        }
        if ("budgetLimitRub" !in columns) {
            db.execSQL("ALTER TABLE receipt_sync_runs ADD COLUMN budgetLimitRub INTEGER")
        }
    }
}
