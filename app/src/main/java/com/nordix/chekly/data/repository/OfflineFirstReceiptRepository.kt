package com.nordix.chekly.data.repository

import com.nordix.chekly.data.model.HistorySync
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptPage
import com.nordix.chekly.data.model.ReceiptRequestError
import com.nordix.chekly.data.model.ReceiptRequestException
import com.nordix.chekly.data.model.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.toReceiptPage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class OfflineFirstReceiptRepository(
    private val remote: ReceiptRemoteDataSource,
    private val local: ReceiptLocalDataSource,
    private val now: () -> Long = System::currentTimeMillis
) : ReceiptRepository {
    private val cacheWrites = Mutex()
    private var sequence = 0L
    private val lastMutations = mutableMapOf<SelectedPeriod, Long>()
    private val savedRefreshes = mutableMapOf<SyncKey, Long>()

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
        val page = result.toReceiptPage()
        if (request == null) {
            local.store(result.receipts)
        } else {
            storeRefresh(SyncKey(period, category, sortOrder), request, result.receipts, page)
        }
        return page
    }

    override suspend fun refreshPeriod(period: SelectedPeriod) {
        val request = nextSequence()
        val receipts = remote.loadMonthReceipts(period)
        val page = ReceiptPage(receipts.isNotEmpty(), receipts.sumOf { it.amountRub }, nextCursor = null)
        storeRefresh(SyncKey(period, null, ReceiptSortOrder.BY_DATE_DESC), request, receipts, page)
    }

    override suspend fun refreshReceipt(id: String) {
        val receipt = remote.loadReceipt(id)
        local.store(listOf(receipt))
    }

    override suspend fun loadReceipt(id: String): Receipt {
        refreshReceipt(id)
        return readReceipt(id)
    }

    override suspend fun saveReceipt(receipt: Receipt): Receipt =
        storeMutation(remote.saveReceipt(receipt))

    override suspend fun createReceipt(receipt: Receipt): Receipt =
        storeMutation(remote.createReceipt(receipt))

    private suspend fun nextSequence(): Long = cacheWrites.withLock { ++sequence }

    private suspend fun storeRefresh(key: SyncKey, request: Long, receipts: List<Receipt>, page: ReceiptPage) {
        cacheWrites.withLock {
            val lastMutation = lastMutations[key.period] ?: 0L
            val lastRefresh = savedRefreshes[key] ?: 0L
            if (request < lastMutation || request < lastRefresh) {
                local.store(receipts)
            } else {
                local.storePage(receipts, key.period, key.category, key.sortOrder, HistorySync(page, now()))
                savedRefreshes[key] = request
            }
        }
    }

    private suspend fun storeMutation(saved: Receipt): Receipt {
        cacheWrites.withLock {
            local.storeChangedReceipt(saved)
            lastMutations[SelectedPeriod(saved.monthIndex, saved.year)] = ++sequence
        }
        return readReceipt(saved.id)
    }

    private suspend fun readReceipt(id: String): Receipt =
        observeReceipt(id).first() ?: throw ReceiptRequestException(ReceiptRequestError.NotFound)

    private data class SyncKey(
        val period: SelectedPeriod,
        val category: String?,
        val sortOrder: ReceiptSortOrder
    )
}
