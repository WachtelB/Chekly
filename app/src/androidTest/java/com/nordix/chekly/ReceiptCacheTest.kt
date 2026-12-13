package com.nordix.chekly

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nordix.chekly.data.local.ReceiptDatabase
import com.nordix.chekly.data.local.RoomReceiptLocalDataSource
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptSearchResponse
import com.nordix.chekly.data.model.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.sampleReceipts
import com.nordix.chekly.data.repository.FileReceiptPhotoRepository
import com.nordix.chekly.data.repository.OfflineFirstReceiptRepository
import com.nordix.chekly.data.repository.ReceiptRemoteDataSource
import com.nordix.chekly.data.repository.observeRefreshedPeriods
import com.nordix.chekly.history.ReceiptDetailState
import com.nordix.chekly.history.ReceiptDetailViewModel
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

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
            val cache = RoomReceiptLocalDataSource(database.receiptDao())
            val repository = OfflineFirstReceiptRepository(TestReceiptSource(originals), cache)

            val page = repository.refreshPage(period, "", null, ReceiptSortOrder.BY_DATE_DESC)
            assertEquals(originals.sumOf { it.amountRub }, page.totalSpentRub)
            assertEquals(originals.toSet(), repository.observeForPeriod(period).first().toSet())
            val sync = repository.readSync(period, null, ReceiptSortOrder.BY_DATE_DESC)
            assertEquals(page, sync?.page)
            assertTrue(context.getDatabasePath(path).isFile)
            database.close()
            database = Room.databaseBuilder(context, ReceiptDatabase::class.java, path).build()

            val reopenedCache = RoomReceiptLocalDataSource(database.receiptDao())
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
        val cache = RoomReceiptLocalDataSource(database.receiptDao())
        val original = sampleReceipts.first()
        val remote = TestReceiptSource(listOf(original))
        val repository = OfflineFirstReceiptRepository(remote, cache)
        val viewModel = withContext(Dispatchers.Main) {
            ReceiptDetailViewModel(repository, FileReceiptPhotoRepository(context)).also { it.load(original.id) }
        }
        try {
            withTimeout(5_000) { viewModel.state.first { it == ReceiptDetailState.Content(original) } }

            val edited = repository.saveReceipt(original.copy(shopName = "Мой магазин"))

            withTimeout(5_000) { viewModel.state.first { it == ReceiptDetailState.Content(edited) } }
            assertEquals(1, remote.detailRequests)
        } finally {
            viewModel.viewModelScope.cancel()
            database.close()
        }
    }

    @Test
    fun refreshedPeriodEmitsNewReceiptWithoutAnotherNetworkRead() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, ReceiptDatabase::class.java).build()
        val period = SelectedPeriod()
        val original = sampleReceipts.first()
        val source = TestReceiptSource(listOf(original))
        val repository = OfflineFirstReceiptRepository(source, RoomReceiptLocalDataSource(database.receiptDao()))
        val updates = Channel<List<Receipt>>(Channel.UNLIMITED)
        val observer = launch {
            repository.observeRefreshedPeriods(listOf(period)).filterNotNull().collect(updates::send)
        }

        try {
            assertEquals(listOf(original), withTimeout(5_000) { updates.receive() })
            val saved = repository.createReceipt(original.copy(id = "new"))
            val changed = withTimeout(5_000) { updates.receive() }
            assertEquals(setOf(original, saved), changed.toSet())
            assertEquals(saved, repository.observeReceipt(saved.id).first())
            assertTrue(repository.readSync(period, null, ReceiptSortOrder.BY_DATE_DESC)?.invalidated == true)
            assertEquals(1, source.searchRequests)
        } finally {
            observer.cancel()
            database.close()
        }
    }

    private class TestReceiptSource(private val receipts: List<Receipt>) : ReceiptRemoteDataSource {
        var searchRequests = 0
            private set
        var detailRequests = 0
            private set

        override suspend fun searchReceipts(
            period: SelectedPeriod,
            query: String,
            category: String?,
            sortOrder: ReceiptSortOrder,
            cursor: String?
        ): ReceiptSearchResponse {
            searchRequests++
            return ReceiptSearchResponse(receipts, hasAnyInPeriod = true, totalSpentRub = receipts.sumOf { it.amountRub })
        }

        override suspend fun loadReceipt(id: String): Receipt {
            detailRequests++
            return receipts.first { it.id == id }
        }

        override suspend fun saveReceipt(receipt: Receipt) = receipt.copy(version = receipt.version + 1)

        override suspend fun createReceipt(receipt: Receipt) = receipt
    }
}
