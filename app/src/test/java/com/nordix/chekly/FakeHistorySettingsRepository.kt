package com.nordix.chekly

import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.repository.HistorySettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeHistorySettingsRepository : HistorySettingsRepository {
    override val sortOrder = MutableStateFlow(ReceiptSortOrder.BY_DATE_DESC)

    override suspend fun saveSortOrder(sortOrder: ReceiptSortOrder) {
        this.sortOrder.value = sortOrder
    }
}
