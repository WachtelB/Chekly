package com.nordix.chekly

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nordix.chekly.data.local.MIGRATION_1_2
import com.nordix.chekly.data.local.MIGRATION_2_3
import com.nordix.chekly.data.local.MIGRATION_3_4
import com.nordix.chekly.data.local.MIGRATION_4_5
import com.nordix.chekly.data.local.ReceiptDatabase
import com.nordix.chekly.data.local.entity.ReceiptSyncRunEntity
import com.nordix.chekly.data.local.RoomReceiptLocalDataSource
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.sync.ReceiptSyncStage
import com.nordix.chekly.data.model.SelectedPeriod
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
            helper.runMigrationsAndValidate(name, 5, true, MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).close()

            val database = Room.databaseBuilder(context, ReceiptDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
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
    fun migrationFromLab9KeepsPendingChangesAndStoresWorkProgress() = runBlocking {
        val context = instrumentation.targetContext
        val name = "receipt-sync-migration-${UUID.randomUUID()}.db"
        try {
            helper.createDatabase(name, 3).use { database ->
                database.execSQL("INSERT INTO receipts VALUES ('pending', 'Магазин', '', 'Разное', '25 окт. 2026, 18:40', 9, 2026, 1)")
                database.execSQL(
                    "INSERT INTO pending_receipt_changes (receiptId, payload, isCreation, conflicted) VALUES ('pending', '{}', 1, 0)"
                )
            }
            helper.runMigrationsAndValidate(name, 5, true, MIGRATION_3_4, MIGRATION_4_5).close()

            val queued = ReceiptSyncRunEntity("work-id", 9, 2026, 1000)
            val downloading = queued.copy(stage = ReceiptSyncStage.Downloading, attempt = 1)
            val database = Room.databaseBuilder(context, ReceiptDatabase::class.java, name)
                .addMigrations(MIGRATION_3_4, MIGRATION_4_5).build()
            try {
                assertEquals(true, database.receiptDao().hasPendingChange("pending"))
                database.receiptSyncRunDao().save(downloading)
                database.receiptSyncRunDao().insertIfMissing(queued)
            } finally {
                database.close()
            }
            val reopened = Room.databaseBuilder(context, ReceiptDatabase::class.java, name)
                .addMigrations(MIGRATION_3_4, MIGRATION_4_5).build()
            try {
                assertEquals(downloading, reopened.receiptSyncRunDao().latest())
            } finally {
                reopened.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun migrationKeepsSyncRunAndAllowsStoringBudgetResult() = runBlocking {
        val context = instrumentation.targetContext
        val name = "receipt-budget-migration-${UUID.randomUUID()}.db"
        try {
            helper.createDatabase(name, 4).use { database ->
                database.execSQL("INSERT INTO receipt_sync_runs VALUES ('work-id', 9, 2026, 1000, 'Downloading', 1, NULL)")
            }
            helper.runMigrationsAndValidate(name, 5, true, MIGRATION_4_5).close()

            val database = Room.databaseBuilder(context, ReceiptDatabase::class.java, name).build()
            try {
                val runs = database.receiptSyncRunDao()
                val previous = checkNotNull(runs.find("work-id"))
                assertEquals(ReceiptSyncStage.Downloading, previous.stage)
                assertNull(previous.budgetSpentRub)
                assertNull(previous.budgetLimitRub)

                runs.updateStage(previous.workId, ReceiptSyncStage.CheckingBudget)
                assertEquals(1, runs.saveBudget(previous.workId, 1200, 1000))
                runs.finishBudgetCheck(previous.workId, ReceiptSyncStage.Succeeded)
            } finally {
                database.close()
            }
            val reopened = Room.databaseBuilder(context, ReceiptDatabase::class.java, name).build()
            try {
                val completed = checkNotNull(reopened.receiptSyncRunDao().latest())
                assertEquals(ReceiptSyncStage.Succeeded, completed.stage)
                assertEquals(1200L, completed.budgetSpentRub)
                assertEquals(1000L, completed.budgetLimitRub)
            } finally {
                reopened.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
