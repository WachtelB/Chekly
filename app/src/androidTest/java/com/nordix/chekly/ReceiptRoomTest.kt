package com.nordix.chekly

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nordix.chekly.data.local.ReceiptDatabase
import com.nordix.chekly.data.local.RoomReceiptLocalDataSource
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.search.ReceiptSearchResponse
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.sync.ReceiptSyncStatus
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.sampleReceipts
import com.nordix.chekly.data.repository.impl.OfflineFirstReceiptRepository
import com.nordix.chekly.data.repository.ReceiptPhotoRepository
import com.nordix.chekly.data.repository.datasource.ReceiptRemoteDataSource
import com.nordix.chekly.data.repository.impl.ReceiptSynchronization
import com.nordix.chekly.data.repository.impl.observeRefreshedPeriods
import com.nordix.chekly.history.detail.ReceiptDetailState
import com.nordix.chekly.history.detail.ReceiptDetailViewModel
import com.nordix.chekly.history.domain.HistoryConnection
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReceiptRoomTest {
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
        val photos = object : ReceiptPhotoRepository {
            override val updates = MutableStateFlow(0L)

            override suspend fun find(id: String): String? = null

            override suspend fun save(id: String, uri: String?) = error("Unexpected photo write")
        }
        val connection = object : HistoryConnection {
            override val hasRemote = true
            override val online = flowOf(true)

            override fun updateToken(token: String) = Unit
        }
        val viewModel = withContext(Dispatchers.Main) {
            ReceiptDetailViewModel(repository, photos, connection).also { it.load(original.id) }
        }
        try {
            withTimeout(5_000) { viewModel.state.first { it == ReceiptDetailState.Content(original) } }

            val edited = repository.saveReceipt(original.copy(shopName = "Мой магазин"))

            withTimeout(5_000) { viewModel.state.first { it == ReceiptDetailState.Content(edited, syncStatus = ReceiptSyncStatus.Pending) } }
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

    @Test
    fun offlineCreateAndEditSurviveReopenAndAreSentInOrder() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "offline-write-${UUID.randomUUID()}.db"
        var database = Room.databaseBuilder(context, ReceiptDatabase::class.java, name).build()
        val remote = TestRemote()
        val original = sampleReceipts.first().copy(
            id = "offline",
            monthIndex = 11,
            year = 2026,
            dateText = "14 дек. 2026, 12:00",
            purchasedAt = "2026-12-14T12:00:00"
        )
        try {
            val repository = OfflineFirstReceiptRepository(remote, RoomReceiptLocalDataSource(database.receiptDao()))
            val saved = repository.createReceipt(original)
            val edited = repository.saveReceipt(saved.copy(shopName = "Локальная правка"))
            assertTrue(remote.writes.isEmpty())

            database.close()
            database = Room.databaseBuilder(context, ReceiptDatabase::class.java, name).build()
            val local = RoomReceiptLocalDataSource(database.receiptDao())
            val reopened = OfflineFirstReceiptRepository(remote, local)
            assertEquals(edited, reopened.loadReceipt(original.id))
            assertEquals(listOf(edited), reopened.observeForPeriod(SelectedPeriod(11, 2026)).first())
            assertEquals(ReceiptSyncStatus.Pending, reopened.observeSyncStatuses().first()[original.id])

            val sync = ReceiptSynchronization(remote, local, local::confirmChange)
            assertEquals(ReceiptRequestError.Offline, sync.syncPending())
            assertEquals(2, local.pendingChanges().size)
            assertTrue(remote.writes.isEmpty())

            remote.online = true
            assertNull(sync.syncPending())
            assertEquals(listOf(original.shopName, edited.shopName), remote.writes)
            assertEquals(edited, reopened.loadReceipt(original.id))
            assertTrue(reopened.observeSyncStatuses().first().isEmpty())
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun serverConflictCannotOverwriteLocalEdit() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, ReceiptDatabase::class.java).build()
        val original = sampleReceipts.first()
        val remote = TestRemote().apply {
            online = true
            latest = original.copy(shopName = "Правка на другом устройстве", version = original.version + 1)
        }
        try {
            val local = RoomReceiptLocalDataSource(database.receiptDao())
            val repository = OfflineFirstReceiptRepository(remote, local)
            local.store(listOf(original))
            val edited = repository.saveReceipt(original.copy(shopName = "Моя правка"))
            repository.refreshPeriod(SelectedPeriod(original.monthIndex, original.year))
            assertEquals(edited, repository.loadReceipt(original.id))

            val sync = ReceiptSynchronization(remote, local, local::confirmChange)
            assertEquals(ReceiptRequestError.Conflict, sync.syncPending())

            assertEquals(edited, repository.loadReceipt(original.id))
            assertEquals(ReceiptSyncStatus.Conflict, repository.observeSyncStatuses().first()[original.id])
        } finally {
            database.close()
        }
    }

    @Test
    fun offlineDeletionSurvivesReopenAndRejectsLateServerData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "offline-delete-${UUID.randomUUID()}.db"
        var database = Room.databaseBuilder(context, ReceiptDatabase::class.java, name).build()
        val original = sampleReceipts.first()
        val remote = TestRemote().apply { latest = original }
        try {
            val local = RoomReceiptLocalDataSource(database.receiptDao())
            val repository = OfflineFirstReceiptRepository(remote, local)
            local.store(listOf(original))
            repository.saveReceipt(original.copy(shopName = "Локальная правка"))
            repository.deleteReceipt(original.id)
            assertTrue(local.pendingChanges().isEmpty())
            assertEquals(null, repository.observeReceipt(original.id).first())

            database.close()
            database = Room.databaseBuilder(context, ReceiptDatabase::class.java, name).build()
            val reopened = RoomReceiptLocalDataSource(database.receiptDao())
            val sync = ReceiptSynchronization(remote, reopened, reopened::confirmChange)
            sync.syncPending()
            assertEquals(listOf(original.id), reopened.pendingDeletions())
            assertEquals(original, remote.latest)

            remote.online = true
            sync.syncPending()
            assertEquals(null, remote.latest)
            assertTrue(reopened.pendingDeletions().isEmpty())
            reopened.store(listOf(original))
            assertEquals(null, reopened.observeReceipt(original.id).first())
        } finally {
            database.close()
            context.deleteDatabase(name)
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

        override suspend fun deleteReceipt(id: String): Unit = error("Unexpected deleteReceipt")
    }

    private class TestRemote : ReceiptRemoteDataSource {
        var online = false
        var latest: Receipt? = null
        val writes = mutableListOf<String>()

        override suspend fun searchReceipts(
            period: SelectedPeriod,
            query: String,
            category: String?,
            sortOrder: ReceiptSortOrder,
            cursor: String?
        ) = ReceiptSearchResponse(listOfNotNull(latest), latest != null, latest?.amountRub ?: 0L)

        override suspend fun loadReceipt(id: String): Receipt =
            latest ?: throw ReceiptRequestException(ReceiptRequestError.NotFound)

        override suspend fun createReceipt(receipt: Receipt): Receipt {
            requireConnection()
            latest = receipt
            writes.add(receipt.shopName)
            return receipt
        }

        override suspend fun saveReceipt(receipt: Receipt): Receipt {
            requireConnection()
            if (latest?.version != receipt.version) throw ReceiptRequestException(ReceiptRequestError.Conflict)
            val saved = receipt.copy(version = receipt.version + 1)
            latest = saved
            writes.add(receipt.shopName)
            return saved
        }

        override suspend fun deleteReceipt(id: String) {
            requireConnection()
            if (latest?.id == id) latest = null
        }

        private fun requireConnection() {
            if (!online) throw ReceiptRequestException(ReceiptRequestError.Offline)
        }
    }
}
