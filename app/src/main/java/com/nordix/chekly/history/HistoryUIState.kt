package com.nordix.chekly.history

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.nordix.chekly.data.MonthlyBudgetLimits
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.SelectedPeriod

@Immutable
sealed interface HistoryListResult {
    data object Loading : HistoryListResult

    @Immutable
    data class Content(
        val receipts: List<Receipt>,
        val totalSpentRub: Long,
        val limits: MonthlyBudgetLimits?,
        @StringRes val limitsErrorRes: Int?
    ) : HistoryListResult

    data object Empty : HistoryListResult

    @Immutable
    data class EmptySearch(
        val query: String,
        val selectedCategory: String?
    ) : HistoryListResult

    @Immutable
    data class Error(@StringRes val messageRes: Int) : HistoryListResult
}

@Immutable
data class HistoryUiState(
    val query: String = "",
    val selectedCategory: String? = null,
    val sortOrder: ReceiptSortOrder = ReceiptSortOrder.BY_DATE_DESC,
    val selectedMonthIndex: Int = SelectedPeriod().monthIndex,
    val selectedYear: Int = SelectedPeriod().year,
    val result: HistoryListResult = HistoryListResult.Loading
)
