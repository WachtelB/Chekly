package com.nordix.chekly

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nordix.chekly.data.local.MIGRATION_1_2
import com.nordix.chekly.data.local.MIGRATION_2_3
import com.nordix.chekly.data.local.MIGRATION_3_6
import com.nordix.chekly.data.local.MIGRATION_4_6
import com.nordix.chekly.data.local.MIGRATION_5_6
import com.nordix.chekly.data.local.ReceiptDatabase
import com.nordix.chekly.data.local.RoomReceiptLocalDataSource
import com.nordix.chekly.data.model.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReceiptMigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation,
        ReceiptDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun migrationKeepsOldReceiptAndItems() = runBlocking {
        val context = instrumentation.targetContext
        val name = "receipt-migration-${UUID.randomUUID()}.db"
        try {
            helper.createDatabase(name, 1).use { database ->
                database.execSQL("INSERT INTO receipts VALUES ('old', 'Магазин', 'Москва', 'Продукты', '25 окт. 2026, 18:40', 9, 2026, 3)")
                database.execSQL("INSERT INTO receipt_items VALUES ('old', 'item', 0, 'Яблоко', 2, 150)")
            }
            helper.runMigrationsAndValidate(name, 6, true, MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_6).close()

            val database = Room.databaseBuilder(context, ReceiptDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_6).build()
            try {
                val store = RoomReceiptLocalDataSource(database.receiptDao())
                val receipt = checkNotNull(store.observeReceipt("old").first())
                assertEquals("Магазин", receipt.shopName)
                assertEquals(3L, receipt.version)
                assertEquals("Яблоко", receipt.items.single().name)
                assertEquals(300L, receipt.amountRub)
                assertNull(store.readSync(SelectedPeriod(), null, ReceiptSortOrder.BY_DATE_DESC))
            } finally {
                database.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun migrationFromLab9Version4KeepsPendingDeletion() {
        val name = "receipt-deletion-migration-${UUID.randomUUID()}.db"
        try {
            helper.createDatabase(name, 4).use { database ->
                database.execSQL("INSERT INTO receipt_deletions VALUES ('deleted', 2026, 9, 1)")
            }
            helper.runMigrationsAndValidate(name, 6, true, MIGRATION_4_6).use { database ->
                database.query("SELECT receiptId FROM receipt_deletions WHERE pending = 1").use {
                    assertTrue(it.moveToFirst())
                    assertEquals("deleted", it.getString(0))
                }
            }
        } finally {
            instrumentation.targetContext.deleteDatabase(name)
        }
    }

    @Test
    fun migrationFromLab10Version5KeepsReceiptsAndSyncData() = runBlocking {
        val context = instrumentation.targetContext
        val name = "receipt-lab10-migration-${UUID.randomUUID()}.db"
        try {
            helper.createDatabase(name, 5).use { database ->
                database.execSQL("INSERT INTO receipts VALUES ('saved', 'Магазин', '', 'Продукты', '25 окт. 2026, 18:40', 9, 2026, 1)")
                database.execSQL(
                    "INSERT INTO pending_receipt_changes (receiptId, payload, isCreation, conflicted) VALUES ('saved', '{}', 1, 0)"
                )
                database.execSQL(
                    "INSERT INTO receipt_sync_runs VALUES ('run', 9, 2026, 1000, 'Succeeded', 1, NULL, 300, 1000)"
                )
            }

            val database = Room.databaseBuilder(context, ReceiptDatabase::class.java, name)
                .addMigrations(MIGRATION_5_6).build()
            try {
                val store = RoomReceiptLocalDataSource(database.receiptDao())
                assertEquals("saved", store.observeReceipt("saved").first()?.id)
                assertTrue(store.hasPendingChange("saved"))
                assertTrue(store.pendingDeletions().isEmpty())
                database.openHelper.readableDatabase.query("SELECT budgetSpentRub FROM receipt_sync_runs WHERE workId = 'run'").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(300L, it.getLong(0))
                }
            } finally {
                database.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
