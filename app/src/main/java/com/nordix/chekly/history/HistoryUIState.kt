package com.nordix.chekly.history

import androidx.compose.runtime.Immutable
import com.nordix.chekly.data.model.MonthlyBudgetLimits
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.data.model.ReceiptRequestError
import com.nordix.chekly.data.model.ReceiptSortOrder
import com.nordix.chekly.data.model.ReceiptSyncStatus
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.normalizeForSearch
import com.nordix.chekly.main.components.allMonths

@Immutable
sealed interface HistoryListResult {
    data object Loading : HistoryListResult

    @Immutable
    data class Content(
        val receipts: List<Receipt>,
        val totalSpentRub: Long,
        val limits: MonthlyBudgetLimits?,
        val limitsLoadFailed: Boolean,
        val nextCursor: String? = null,
        val nextPage: HistoryNextPage = HistoryNextPage.Idle
    ) : HistoryListResult

    data object Empty : HistoryListResult
    data object Offline : HistoryListResult

    @Immutable
    data class EmptySearch(
        val query: String,
        val selectedCategory: String?
    ) : HistoryListResult

    @Immutable
    data class Error(val error: ReceiptRequestError) : HistoryListResult
}

@Immutable
sealed interface HistoryNextPage {
    data object Idle : HistoryNextPage
    data object Loading : HistoryNextPage
    data class Error(val error: ReceiptRequestError) : HistoryNextPage
}

@Immutable
data class HistoryUiState(
    val query: String = "",
    val selectedCategory: String? = null,
    val sortOrder: ReceiptSortOrder = ReceiptSortOrder.BY_DATE_DESC,
    val selectedMonthIndex: Int = 9,
    val selectedYear: Int = 2026,
    val availableCategories: List<String> = ReceiptCategory.entries.map { it.storedName },
    val result: HistoryListResult = HistoryListResult.Loading,
    val retryBlocked: Boolean = false,
    val savedReceipts: SavedReceiptsNotice? = null,
    val lastSyncedAtMillis: Long? = null,
    val refreshing: Boolean = false,
    val sortSaveFailed: Boolean = false,
    val syncStatus: ReceiptSyncStatus = ReceiptSyncStatus.Synced
) {
    val selectedMonth: String
        get() = allMonths.getOrElse(selectedMonthIndex) { allMonths.first() }

    val periodText: String
        get() = "$selectedMonth $selectedYear"
}

@Immutable
data class SavedReceiptsNotice(val error: ReceiptRequestError?, val stale: Boolean)

internal data class HistorySearchParams(
    val period: SelectedPeriod,
    val normalizedQuery: String,
    val category: String?,
    val sortOrder: ReceiptSortOrder,
    val simulateLimitsError: Boolean
) {
    val searchQuery: String get() = if (simulateLimitsError) "" else normalizedQuery
    val canUseCachedPage: Boolean get() = normalizedQuery.isEmpty()

    fun matches(state: HistoryUiState): Boolean =
        state.query.normalizeForSearch() == normalizedQuery &&
            state.selectedMonthIndex == period.monthIndex && state.selectedYear == period.year &&
            state.selectedCategory == category && state.sortOrder == sortOrder
}
