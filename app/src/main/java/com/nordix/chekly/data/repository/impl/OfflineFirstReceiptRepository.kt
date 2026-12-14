package com.nordix.chekly.data.repository.impl

import com.nordix.chekly.data.model.search.HistorySync
import com.nordix.chekly.data.model.sync.PendingReceiptChange
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.data.model.search.ReceiptPage
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.search.toReceiptPage
import com.nordix.chekly.data.repository.ReceiptRepository
import com.nordix.chekly.data.repository.datasource.ReceiptLocalDataSource
import com.nordix.chekly.data.repository.datasource.ReceiptRemoteDataSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class OfflineFirstReceiptRepository(
    private val remote: ReceiptRemoteDataSource,
    private val local: ReceiptLocalDataSource,
    private val now: () -> Long = System::currentTimeMillis,
    private val onReceiptChanged: () -> Unit = {}
) : ReceiptRepository {
    private val cacheWrites = Mutex()
    private var sequence = 0L
    private val lastMutations = mutableMapOf<SelectedPeriod, Long>()
    private val savedRefreshes = mutableMapOf<SyncKey, Long>()
    private val synchronization = ReceiptSynchronization(remote, local, ::confirmChange)

    suspend fun syncPending() = synchronization.syncPending()

    suspend fun hasPendingSync() = local.pendingChanges().isNotEmpty() || local.pendingDeletions().isNotEmpty()

    override fun observeSyncStatuses() = local.observeChanges()

    override fun observeForPeriod(period: SelectedPeriod) = local.observeForPeriod(period)

    override fun observeReceipt(id: String) = local.observeReceipt(id)

    override fun observeSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder) =
        local.observeSync(period, category, sortOrder)

    override suspend fun readSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder) =
        local.readSync(period, category, sortOrder)

    override suspend fun refreshPage(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        cursor: String?
    ): ReceiptPage {
        val request = if (query.isEmpty() && cursor == null) nextSequence() else null
        val result = remote.searchReceipts(period, query, category, sortOrder, cursor)
        return cacheWrites.withLock {
            val page = pageWithLocalDeletions(period, category, result.receipts, result.toReceiptPage())
            if (request == null) {
                local.store(result.receipts)
            } else {
                storeRefresh(SyncKey(period, category, sortOrder), request, result.receipts, page)
            }
            page
        }
    }

    override suspend fun refreshPeriod(period: SelectedPeriod) {
        val request = nextSequence()
        val receipts = remote.loadMonthReceipts(period)
        val page = ReceiptPage(receipts.isNotEmpty(), receipts.sumOf { it.amountRub }, nextCursor = null)
        cacheWrites.withLock {
            val visiblePage = pageWithLocalDeletions(period, null, receipts, page)
            storeRefresh(SyncKey(period, null, ReceiptSortOrder.BY_DATE_DESC), request, receipts, visiblePage)
        }
    }

    override suspend fun refreshReceipt(id: String) {
        if (local.isDeleted(id)) throw ReceiptRequestException(ReceiptRequestError.NotFound)
        if (local.hasPendingChange(id)) return
        val receipt = remote.loadReceipt(id)
        local.store(listOf(receipt))
    }

    override suspend fun loadReceipt(id: String): Receipt {
        observeReceipt(id).first()?.let { return it }
        refreshReceipt(id)
        return observeReceipt(id).first() ?: throw ReceiptRequestException(ReceiptRequestError.NotFound)
    }

    override suspend fun saveReceipt(receipt: Receipt): Receipt = storeLocalChange(receipt, isCreation = false)

    override suspend fun createReceipt(receipt: Receipt): Receipt = storeLocalChange(receipt, isCreation = true)

    override suspend fun deleteReceipt(id: String) {
        cacheWrites.withLock {
            val period = local.deleteLocal(id) ?: return
            lastMutations[period] = ++sequence
        }
        onReceiptChanged()
    }

    private suspend fun nextSequence(): Long = cacheWrites.withLock { ++sequence }

    private suspend fun storeRefresh(key: SyncKey, request: Long, receipts: List<Receipt>, page: ReceiptPage) {
        val lastMutation = lastMutations[key.period] ?: 0L
        val lastRefresh = savedRefreshes[key] ?: 0L
        if (request < lastMutation || request < lastRefresh) {
            local.store(receipts)
        } else {
            local.storePage(receipts, key.period, key.category, key.sortOrder, HistorySync(page, now()))
            savedRefreshes[key] = request
        }
    }

    private suspend fun pageWithLocalDeletions(
        period: SelectedPeriod,
        category: String?,
        incoming: List<Receipt>,
        page: ReceiptPage
    ): ReceiptPage {
        if (!local.hasPendingDeletion(period)) return page
        local.store(incoming)
        val visible = local.observeForPeriod(period).first()
        val total = visible.filter { category == null || ReceiptCategory.matches(it.category, category) }
            .sumOf { it.amountRub }
        return page.copy(hasAnyInPeriod = visible.isNotEmpty(), totalSpentRub = total)
    }

    private suspend fun storeLocalChange(receipt: Receipt, isCreation: Boolean): Receipt {
        val saved = cacheWrites.withLock {
            local.saveLocalChange(receipt, isCreation).also { markChanged(it) }
        }
        onReceiptChanged()
        return saved
    }

    private suspend fun confirmChange(change: PendingReceiptChange, receipt: Receipt) {
        cacheWrites.withLock {
            local.confirmChange(change, receipt)
            markChanged(receipt)
        }
    }

    private fun markChanged(receipt: Receipt) {
        lastMutations[SelectedPeriod(receipt.monthIndex, receipt.year)] = ++sequence
    }

    private data class SyncKey(
        val period: SelectedPeriod,
        val category: String?,
        val sortOrder: ReceiptSortOrder
    )
}
