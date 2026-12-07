package com.nordix.chekly.data.local

import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.SelectedPeriod
import kotlinx.coroutines.flow.map

internal class LocalReceiptStore(private val dao: ReceiptDao) {
    fun observeForPeriod(period: SelectedPeriod) =
        dao.observeForPeriod(period.year, period.monthIndex).map { rows -> rows.map { it.toDomain() } }

    fun observeReceipt(id: String) = dao.observeReceipt(id).map { it?.toDomain() }

    suspend fun readSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder) =
        dao.readSync(period.year, period.monthIndex, category.orEmpty(), sortOrder.name)?.toDomain()

    suspend fun store(receipts: List<Receipt>) {
        dao.saveAll(receipts.map { it.toLocal() })
    }

    suspend fun storePage(receipts: List<Receipt>, sync: HistorySyncEntity) {
        dao.savePage(receipts.map { it.toLocal() }, sync)
    }

    suspend fun storeEditedReceipt(receipt: Receipt) {
        dao.saveEditedReceipt(receipt.toLocal())
    }
}
