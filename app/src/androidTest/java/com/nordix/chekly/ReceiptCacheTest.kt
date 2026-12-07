package com.nordix.chekly

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nordix.chekly.data.CachedReceiptRepository
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptDataSource
import com.nordix.chekly.data.ReceiptSearchResponse
import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.SelectedPeriod
import com.nordix.chekly.data.local.LocalReceiptStore
import com.nordix.chekly.data.local.ReceiptDatabase
import com.nordix.chekly.data.sampleReceipts
import com.nordix.chekly.history.ReceiptDetailState
import com.nordix.chekly.history.ReceiptDetailViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReceiptCacheTest {
    @Test
    fun downloadedReceiptsAndTheirItemsSurviveDatabaseReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val path = context.noBackupFilesDir.resolve("receipt-test-${UUID.randomUUID()}.db").absolutePath
        var database = Room.databaseBuilder(context, ReceiptDatabase::class.java, path).build()
        val originals = sampleReceipts.take(2).reversed()
        val period = SelectedPeriod()
        try {
            val cache = LocalReceiptStore(database.receiptDao())
            val repository = CachedReceiptRepository(TestReceiptSource(originals), cache) {}

            val page = repository.refreshPage(period, "", null, ReceiptSortOrder.BY_DATE_DESC)
            assertEquals(originals.sumOf { it.amountRub }, page.totalSpentRub)
            assertEquals(originals.toSet(), repository.observeForPeriod(period).first().toSet())
            val sync = repository.readSync(period, null, ReceiptSortOrder.BY_DATE_DESC)
            assertEquals(page, sync?.page)
            assertTrue(context.getDatabasePath(path).isFile)
            database.close()
            database = Room.databaseBuilder(context, ReceiptDatabase::class.java, path).build()

            val reopenedCache = LocalReceiptStore(database.receiptDao())
            assertEquals(originals.toSet(), reopenedCache.observeForPeriod(period).first().toSet())
            assertEquals(sync, reopenedCache.readSync(period, null, ReceiptSortOrder.BY_DATE_DESC))
            val original = originals.last()
            assertEquals(original, reopenedCache.observeReceipt(original.id).first())

            val invalid = original.copy(version = original.version + 1, items = List(2) { original.items.first() })
            assertTrue(runCatching { reopenedCache.store(listOf(invalid)) }.isFailure)
            assertEquals(original, reopenedCache.observeReceipt(original.id).first())
        } finally {
            database.close()
            context.deleteDatabase(path)
        }
    }

    @Test
    fun openReceiptDetailsFollowRoomChanges() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, ReceiptDatabase::class.java).build()
        val cache = LocalReceiptStore(database.receiptDao())
        val original = sampleReceipts.first()
        val remote = TestReceiptSource(listOf(original))
        val repository = CachedReceiptRepository(remote, cache) {}
        val viewModel = withContext(Dispatchers.Main) {
            ReceiptDetailViewModel(repository).also { it.load(original.id) }
        }
        try {
            withTimeout(5_000) { viewModel.state.first { it == ReceiptDetailState.Content(original) } }

            val edited = original.copy(shopName = "Мой магазин", version = original.version + 1)
            cache.store(listOf(edited))

            withTimeout(5_000) { viewModel.state.first { it == ReceiptDetailState.Content(edited) } }
            assertEquals(1, remote.detailRequests)
        } finally {
            viewModel.viewModelScope.cancel()
            database.close()
        }
    }

    private class TestReceiptSource(private val receipts: List<Receipt>) : ReceiptDataSource {
        var detailRequests = 0
            private set

        override suspend fun searchReceipts(
            period: SelectedPeriod,
            query: String,
            category: String?,
            sortOrder: ReceiptSortOrder,
            cursor: String?
        ) = ReceiptSearchResponse(receipts, hasAnyInPeriod = true, totalSpentRub = receipts.sumOf { it.amountRub })

        override suspend fun loadReceipt(id: String): Receipt {
            detailRequests++
            return receipts.first { it.id == id }
        }

        override suspend fun saveReceipt(receipt: Receipt) = receipt
    }
}
