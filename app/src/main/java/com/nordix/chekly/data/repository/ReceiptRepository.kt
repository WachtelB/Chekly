package com.nordix.chekly.data.repository

import com.nordix.chekly.data.model.HistorySync
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptPage
import com.nordix.chekly.data.model.ReceiptSortOrder
import com.nordix.chekly.data.model.ReceiptSyncStatus
import com.nordix.chekly.data.model.SelectedPeriod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

interface ReceiptRepository {
    fun observeSyncStatuses(): Flow<Map<String, ReceiptSyncStatus>> = flowOf(emptyMap())

    fun observeForPeriod(period: SelectedPeriod): Flow<List<Receipt>>

    fun observeReceipt(id: String): Flow<Receipt?>

    fun observeSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder): Flow<HistorySync?> =
        emptyFlow()

    suspend fun readSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder): HistorySync? = null

    suspend fun refreshPage(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        cursor: String? = null
    ): ReceiptPage

    suspend fun refreshPeriod(period: SelectedPeriod)

    suspend fun refreshReceipt(id: String)

    suspend fun loadReceipt(id: String): Receipt

    suspend fun saveReceipt(receipt: Receipt): Receipt

    suspend fun createReceipt(receipt: Receipt): Receipt

    suspend fun deleteReceipt(id: String)
}
