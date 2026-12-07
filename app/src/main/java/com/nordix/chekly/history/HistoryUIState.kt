package com.nordix.chekly.history

import androidx.compose.runtime.Immutable
import com.nordix.chekly.data.MonthlyBudgetLimits
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptRequestError
import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.SelectedPeriod
import com.nordix.chekly.data.normalizeForSearch
import com.nordix.chekly.main.components.allMonths

@Immutable
sealed interface HistoryListResult {
    data object Loading : HistoryListResult

    @Immutable
    data class Content(
        val receipts: List<Receipt>,
        val totalSpentRub: Long,
        val limits: MonthlyBudgetLimits?,
        val limitsError: String?,
        val nextCursor: String? = null,
        val nextPage: HistoryNextPage = HistoryNextPage.Idle
    ) : HistoryListResult

    data object Empty : HistoryListResult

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
    val availableCategories: List<String> = listOf("Продукты", "Транспорт", "Кафе", "Развлечения"),
    val result: HistoryListResult = HistoryListResult.Loading,
    val retryBlocked: Boolean = false,
    val savedReceipts: SavedReceiptsNotice? = null
) {
    val selectedMonth: String
        get() = allMonths.getOrElse(selectedMonthIndex) { allMonths.first() }

    val periodText: String
        get() = "$selectedMonth $selectedYear"
}

@Immutable
data class SavedReceiptsNotice(val error: ReceiptRequestError?)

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
