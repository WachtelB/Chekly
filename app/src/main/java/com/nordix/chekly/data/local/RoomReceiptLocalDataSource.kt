package com.nordix.chekly.data.local

import com.nordix.chekly.data.model.HistorySync
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.repository.ReceiptLocalDataSource
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal class RoomReceiptLocalDataSource(private val dao: ReceiptDao) : ReceiptLocalDataSource {
    override fun observeForPeriod(period: SelectedPeriod) =
        dao.observeForPeriod(period.year, period.monthIndex)
            .map { rows -> rows.map { it.toDomain() } }
            .distinctUntilChanged()

    override fun observeReceipt(id: String) = dao.observeReceipt(id).map { it?.toDomain() }.distinctUntilChanged()

    override fun observeSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder) =
        dao.observeSync(period.year, period.monthIndex, category.orEmpty(), sortOrder.name)
            .map { it?.toDomain() }
            .distinctUntilChanged()

    override suspend fun readSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder) =
        dao.readSync(period.year, period.monthIndex, category.orEmpty(), sortOrder.name)?.toDomain()

    override suspend fun store(receipts: List<Receipt>) {
        dao.saveAll(receipts.map { it.toLocal() })
    }

    override suspend fun storePage(
        receipts: List<Receipt>,
        period: SelectedPeriod,
        category: String?,
        sortOrder: ReceiptSortOrder,
        sync: HistorySync
    ) {
        dao.savePage(receipts.map { it.toLocal() }, HistorySyncEntity(
            year = period.year,
            monthIndex = period.monthIndex,
            category = category.orEmpty(),
            sortOrder = sortOrder.name,
            syncedAtMillis = sync.syncedAtMillis,
            invalidated = sync.invalidated,
            hasAnyInPeriod = sync.page.hasAnyInPeriod,
            totalSpentRub = sync.page.totalSpentRub,
            nextCursor = sync.page.nextCursor
        ))
    }

    override suspend fun storeChangedReceipt(receipt: Receipt) {
        dao.saveEditedReceipt(receipt.toLocal())
    }
}
