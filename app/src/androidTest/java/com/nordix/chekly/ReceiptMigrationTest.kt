package com.nordix.chekly

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nordix.chekly.data.local.MIGRATION_1_2
import com.nordix.chekly.data.local.MIGRATION_2_3
import com.nordix.chekly.data.local.ReceiptDatabase
import com.nordix.chekly.data.local.RoomReceiptLocalDataSource
import com.nordix.chekly.data.model.ReceiptSortOrder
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
            helper.runMigrationsAndValidate(name, 3, true, MIGRATION_1_2, MIGRATION_2_3).close()

            val database = Room.databaseBuilder(context, ReceiptDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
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
}
