package com.nordix.chekly.data.repository.datasource

import com.nordix.chekly.data.model.search.HistorySync
import com.nordix.chekly.data.model.sync.PendingReceiptChange
import com.nordix.chekly.data.model.sync.ReceiptSyncStatus
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import kotlinx.coroutines.flow.Flow

internal interface ReceiptLocalDataSource {
    fun observeForPeriod(period: SelectedPeriod): Flow<List<Receipt>>
    fun observeReceipt(id: String): Flow<Receipt?>
    fun observeSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder): Flow<HistorySync?>
    suspend fun readSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder): HistorySync?
    suspend fun store(receipts: List<Receipt>)
    suspend fun storePage(
        receipts: List<Receipt>,
        period: SelectedPeriod,
        category: String?,
        sortOrder: ReceiptSortOrder,
        sync: HistorySync
    )
    fun observeChanges(): Flow<Map<String, ReceiptSyncStatus>>
    suspend fun hasPendingChange(id: String): Boolean
    suspend fun saveLocalChange(receipt: Receipt, isCreation: Boolean): Receipt
    suspend fun pendingChanges(): List<PendingReceiptChange>
    suspend fun confirmChange(change: PendingReceiptChange, receipt: Receipt)
    suspend fun markConflict(change: PendingReceiptChange)
    suspend fun isDeleted(id: String): Boolean
    suspend fun deleteLocal(id: String): SelectedPeriod?
    suspend fun pendingDeletions(): List<String>
    suspend fun hasPendingDeletion(period: SelectedPeriod): Boolean
    suspend fun confirmDeletion(id: String)
}
