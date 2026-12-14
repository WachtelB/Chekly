package com.nordix.chekly

import com.nordix.chekly.data.model.search.HistorySync
import com.nordix.chekly.data.model.sync.PendingReceiptChange
import com.nordix.chekly.data.model.sync.ReceiptSyncStatus
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.search.ReceiptPage
import com.nordix.chekly.data.model.search.ReceiptSearchResponse
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.sampleReceipts
import com.nordix.chekly.data.repository.impl.OfflineFirstReceiptRepository
import com.nordix.chekly.data.repository.datasource.ReceiptLocalDataSource
import com.nordix.chekly.data.repository.datasource.ReceiptRemoteDataSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineFirstReceiptRepositoryTest {
    private val receipt = sampleReceipts.first()
    private val month = SelectedPeriod(receipt.monthIndex, receipt.year)
    private val sortOrder = ReceiptSortOrder.BY_DATE_DESC

    @Test
    fun savingCanFinishWhileARefreshIsWaitingForTheNetwork() = runTest {
        val releaseRefresh = CompletableDeferred<Unit>()
        val local = TestLocal(receipt)
        val remote = TestRemote(receipt) { releaseRefresh.await() }
        val repository = OfflineFirstReceiptRepository(remote, local, now = { 2000L })
        val refresh = async { repository.refreshPage(month, "", null, sortOrder) }
        runCurrent()

        val savedReceipt = async { repository.saveReceipt(receipt.copy(shopName = "Edited shop")) }
        runCurrent()

        assertTrue(!refresh.isCompleted)
        assertTrue(savedReceipt.isCompleted)
        val updated = savedReceipt.await()
        releaseRefresh.complete(Unit)
        refresh.await()

        assertEquals(updated, repository.observeReceipt(receipt.id).first())
        assertEquals(true, repository.readSync(month, null, sortOrder)?.invalidated)
    }

    private class TestRemote(
        private val receipt: Receipt,
        private val awaitSearch: suspend () -> Unit
    ) : ReceiptRemoteDataSource {
        override suspend fun searchReceipts(
            period: SelectedPeriod,
            query: String,
            category: String?,
            sortOrder: ReceiptSortOrder,
            cursor: String?
        ): ReceiptSearchResponse {
            awaitSearch()
            return ReceiptSearchResponse(listOf(receipt), true, receipt.amountRub)
        }

        override suspend fun loadReceipt(id: String): Receipt = error("Unexpected loadReceipt")

        override suspend fun saveReceipt(receipt: Receipt): Receipt = receipt.copy(version = receipt.version + 1)

        override suspend fun createReceipt(receipt: Receipt): Receipt = error("Unexpected createReceipt")

        override suspend fun deleteReceipt(id: String): Unit = error("Unexpected deleteReceipt")
    }

    private class TestLocal(receipt: Receipt) : ReceiptLocalDataSource {
        private val state = MutableStateFlow(listOf(receipt))
        private val sync = MutableStateFlow(HistorySync(ReceiptPage(true, receipt.amountRub, null), 1000L))

        override fun observeForPeriod(period: SelectedPeriod) = state

        override fun observeReceipt(id: String) = state.map { receipts -> receipts.find { it.id == id } }

        override fun observeSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder) = sync

        override suspend fun readSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder) =
            sync.value

        override suspend fun store(receipts: List<Receipt>) {
            val updated = state.value.associateBy { it.id }.toMutableMap()
            for (receipt in receipts) {
                if ((updated[receipt.id]?.version ?: 0L) <= receipt.version) updated[receipt.id] = receipt
            }
            state.value = updated.values.toList()
        }

        override suspend fun storePage(
            receipts: List<Receipt>,
            period: SelectedPeriod,
            category: String?,
            sortOrder: ReceiptSortOrder,
            sync: HistorySync
        ) {
            store(receipts)
            this.sync.value = sync
        }

        override fun observeChanges() = MutableStateFlow(emptyMap<String, ReceiptSyncStatus>())

        override suspend fun hasPendingChange(id: String) = false

        override suspend fun saveLocalChange(receipt: Receipt, isCreation: Boolean): Receipt {
            val saved = receipt.copy(version = if (isCreation) receipt.version else receipt.version + 1)
            store(listOf(saved))
            sync.value = sync.value.copy(invalidated = true)
            return saved
        }

        override suspend fun pendingChanges(): List<PendingReceiptChange> = emptyList()

        override suspend fun confirmChange(change: PendingReceiptChange, receipt: Receipt) =
            error("Unexpected sync confirmation")

        override suspend fun markConflict(change: PendingReceiptChange) = error("Unexpected sync conflict")

        override suspend fun isDeleted(id: String) = false

        override suspend fun deleteLocal(id: String): SelectedPeriod? = error("Unexpected deleteLocal")

        override suspend fun pendingDeletions(): List<String> = emptyList()

        override suspend fun hasPendingDeletion(period: SelectedPeriod) = false

        override suspend fun confirmDeletion(id: String): Unit = error("Unexpected confirmDeletion")
    }
}
