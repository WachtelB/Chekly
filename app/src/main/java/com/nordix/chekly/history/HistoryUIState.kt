package com.nordix.chekly.history

import androidx.compose.runtime.Immutable
import com.nordix.chekly.data.MonthlyBudgetLimits
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.SelectedPeriod
import com.nordix.chekly.main.components.allMonths

@Immutable
sealed interface HistoryListResult {
    data object Loading : HistoryListResult

    @Immutable
    data class Content(
        val receipts: List<Receipt>,
        val totalSpentRub: Long,
        val limits: MonthlyBudgetLimits?,
        val limitsError: String?
    ) : HistoryListResult

    data object Empty : HistoryListResult

    @Immutable
    data class EmptySearch(
        val query: String,
        val selectedCategory: String?
    ) : HistoryListResult

    @Immutable
    data class Error(val message: String) : HistoryListResult
}

@Immutable
data class HistoryUiState(
    val query: String = "",
    val selectedCategory: String? = null,
    val sortOrder: ReceiptSortOrder = ReceiptSortOrder.BY_DATE_DESC,
    val selectedMonthIndex: Int = 9,
    val selectedYear: Int = 2026,
    val availableCategories: List<String> = listOf("Продукты", "Транспорт", "Кафе", "Развлечения"),
    val result: HistoryListResult = HistoryListResult.Loading
) {
    val selectedMonth: String
        get() = allMonths.getOrElse(selectedMonthIndex) { allMonths.first() }

    val periodText: String
        get() = "$selectedMonth $selectedYear"
}

internal data class HistorySearchParams(
    val period: SelectedPeriod,
    val normalizedQuery: String,
    val category: String?,
    val sortOrder: ReceiptSortOrder,
    val simulateLimitsError: Boolean,
    val retryTick: Int
)
