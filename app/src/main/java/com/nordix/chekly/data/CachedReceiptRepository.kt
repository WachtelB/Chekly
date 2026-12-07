package com.nordix.chekly.data

import com.nordix.chekly.data.local.LocalReceiptStore

internal class CachedReceiptRepository(
    private val remote: ReceiptDataSource,
    private val local: LocalReceiptStore,
    private val onReceiptSaved: (Receipt) -> Unit
) : ReceiptDataSource {
    override suspend fun searchReceipts(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        cursor: String?
    ): ReceiptSearchResponse {
        val page = remote.searchReceipts(period, query, category, sortOrder, cursor)
        local.store(page.receipts)
        return page.copy(receipts = local.readInOrder(page.receipts.map { it.id }))
    }

    override suspend fun loadReceipt(id: String): Receipt = storeAndRead(remote.loadReceipt(id))

    override suspend fun saveReceipt(receipt: Receipt): Receipt {
        val saved = storeAndRead(remote.saveReceipt(receipt))
        onReceiptSaved(saved)
        return saved
    }

    private suspend fun storeAndRead(receipt: Receipt): Receipt {
        local.store(listOf(receipt))
        return local.readInOrder(listOf(receipt.id)).single()
    }
}
