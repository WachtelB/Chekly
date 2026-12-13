package com.nordix.chekly.data.repository

import com.nordix.chekly.data.model.ReceiptSortOrder
import kotlinx.coroutines.flow.Flow

interface HistorySettingsRepository {
    val sortOrder: Flow<ReceiptSortOrder>

    suspend fun saveSortOrder(sortOrder: ReceiptSortOrder)
}
