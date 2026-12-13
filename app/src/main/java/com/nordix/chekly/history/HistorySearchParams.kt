package com.nordix.chekly.history

import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.SelectedPeriod
import com.nordix.chekly.data.normalizeForSearch

internal data class HistorySearchParams(
    val period: SelectedPeriod,
    val normalizedQuery: String,
    val category: String?,
    val sortOrder: ReceiptSortOrder,
    val simulateLimitsError: Boolean,
    val retryTick: Int
) {
    val searchQuery: String get() = if (simulateLimitsError) "" else normalizedQuery

    fun matches(state: HistoryUiState): Boolean =
        state.query.normalizeForSearch() == normalizedQuery &&
            state.selectedMonthIndex == period.monthIndex && state.selectedYear == period.year &&
            state.selectedCategory == category && state.sortOrder == sortOrder
}
