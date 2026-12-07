package com.nordix.chekly.data

import kotlinx.coroutines.flow.Flow

interface ReceiptHistorySource {
    fun observeForPeriod(period: SelectedPeriod): Flow<List<Receipt>>

    suspend fun readSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder): HistorySync? = null

    suspend fun refreshPage(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        cursor: String? = null
    ): ReceiptPage
}

interface HistoryReceiptRepository : ReceiptHistorySource, ReceiptDetailsDataSource {
    fun observeReceipt(id: String): Flow<Receipt?>
    suspend fun refreshReceipt(id: String)
}

data class ReceiptPage(
    val hasAnyInPeriod: Boolean,
    val totalSpentRub: Long,
    val nextCursor: String?
)

data class HistorySync(val page: ReceiptPage, val syncedAtMillis: Long, val invalidated: Boolean = false)

internal fun ReceiptSearchResponse.toReceiptPage() = ReceiptPage(hasAnyInPeriod, totalSpentRub, nextCursor)
