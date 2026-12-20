package com.nordix.chekly.data.local

import com.nordix.chekly.data.local.dao.ReceiptDao
import com.nordix.chekly.data.local.entity.HistorySyncEntity
import com.nordix.chekly.data.local.entity.PendingReceiptChangeEntity
import com.nordix.chekly.data.local.entity.toLocal
import com.nordix.chekly.data.model.search.HistorySync
import com.nordix.chekly.data.model.sync.PendingReceiptChange
import com.nordix.chekly.data.model.sync.ReceiptSyncStatus
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.repository.datasource.ReceiptLocalDataSource
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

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
        )
        )
    }

    override fun observeChanges() = dao.observeChanges().map { changes ->
        changes.associate { (receiptId, conflicted) ->
            receiptId to if (conflicted) ReceiptSyncStatus.Conflict else ReceiptSyncStatus.Pending
        }
    }.distinctUntilChanged()

    override suspend fun hasPendingChange(id: String) = dao.hasPendingChange(id)

    override suspend fun saveLocalChange(receipt: Receipt, isCreation: Boolean) = dao.saveLocalChange(
        receipt.toLocal(),
        PendingReceiptChangeEntity(
            receiptId = receipt.id,
            payload = Json.encodeToString(receipt),
            isCreation = isCreation
        )
    ).toDomain()

    override suspend fun pendingChanges() = dao.pendingChanges().map { it.toDomain() }

    override suspend fun confirmChange(change: PendingReceiptChange, receipt: Receipt) {
        dao.confirmChange(change.id, receipt.toLocal())
    }

    override suspend fun markConflict(change: PendingReceiptChange) {
        dao.markConflict(change.id)
    }

    override suspend fun isDeleted(id: String) = dao.isDeleted(id)

    override suspend fun deleteLocal(id: String) =
        dao.deleteLocal(id)?.let { SelectedPeriod(it.monthIndex, it.year) }

    override suspend fun pendingDeletions() = dao.pendingDeletions()

    override suspend fun hasPendingDeletion(period: SelectedPeriod) =
        dao.hasPendingDeletion(period.year, period.monthIndex)

    override suspend fun confirmDeletion(id: String) = dao.confirmDeletion(id)
}
