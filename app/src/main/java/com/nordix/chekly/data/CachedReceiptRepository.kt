package com.nordix.chekly.data

import com.nordix.chekly.data.local.HistorySyncEntity
import com.nordix.chekly.data.local.LocalReceiptStore
import kotlinx.coroutines.flow.first

internal class CachedReceiptRepository(
    private val remote: ReceiptDataSource,
    private val local: LocalReceiptStore,
    private val onReceiptSaved: (Receipt) -> Unit
) : HistoryReceiptRepository {
    override fun observeForPeriod(period: SelectedPeriod) = local.observeForPeriod(period)

    override fun observeReceipt(id: String) = local.observeReceipt(id)

    override suspend fun readSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder) =
        local.readSync(period, category, sortOrder)

    override suspend fun refreshPage(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        cursor: String?
    ): ReceiptPage {
        val page = remote.searchReceipts(period, query, category, sortOrder, cursor)
        if (query.isEmpty() && cursor == null) {
            local.storePage(page.receipts, HistorySyncEntity(
                year = period.year,
                monthIndex = period.monthIndex,
                category = category.orEmpty(),
                sortOrder = sortOrder.name,
                syncedAtMillis = System.currentTimeMillis(),
                hasAnyInPeriod = page.hasAnyInPeriod,
                totalSpentRub = page.totalSpentRub,
                nextCursor = page.nextCursor
            ))
        } else {
            local.store(page.receipts)
        }
        return page.toReceiptPage()
    }

    override suspend fun refreshReceipt(id: String) {
        local.store(listOf(remote.loadReceipt(id)))
    }

    override suspend fun loadReceipt(id: String): Receipt {
        refreshReceipt(id)
        return readReceipt(id)
    }

    override suspend fun saveReceipt(receipt: Receipt): Receipt {
        val updated = remote.saveReceipt(receipt)
        local.storeEditedReceipt(updated)
        val saved = readReceipt(updated.id)
        onReceiptSaved(saved)
        return saved
    }

    private suspend fun readReceipt(id: String): Receipt =
        observeReceipt(id).first() ?: throw ReceiptRequestException(ReceiptRequestError.NotFound)
}
