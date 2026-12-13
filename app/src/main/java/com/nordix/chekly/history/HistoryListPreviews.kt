package com.nordix.chekly.history

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.nordix.chekly.data.model.MonthlyBudgetLimits
import com.nordix.chekly.data.model.sampleReceipts
import com.nordix.chekly.ui.theme.CheklyTheme

private val octoberReceipts = sampleReceipts.filter { it.monthIndex == 9 && it.year == 2026 }

private val previewContent = HistoryListResult.Content(
    receipts = octoberReceipts,
    totalSpentRub = octoberReceipts.sumOf { it.amountRub },
    limits = MonthlyBudgetLimits(totalLimitRub = 27_000L, byCategory = emptyMap()),
    limitsError = null
)

@Preview(name = "History - Budget limits", showBackground = true)
@Composable
private fun HistoryBudgetPreview() {
    HistoryScreenPreview(HistoryUiState(result = previewContent))
}

@Preview(name = "History - Budget error", showBackground = true)
@Composable
private fun HistoryBudgetErrorPreview() {
    HistoryScreenPreview(
        HistoryUiState(
            result = previewContent.copy(
                limits = null,
                limitsError = "Лимиты бюджета временно недоступны"
            )
        )
    )
}

@Preview(name = "History - Empty search", showBackground = true)
@Composable
private fun HistoryEmptySearchPreview() {
    val query = "абракадабра"
    HistoryScreenPreview(
        HistoryUiState(
            query = query,
            result = HistoryListResult.EmptySearch(query, selectedCategory = null)
        )
    )
}

@Composable
private fun HistoryScreenPreview(state: HistoryUiState) {
    CheklyTheme(dynamicColor = false) {
        HistoryListScreen(
            state = state,
            onQueryChange = {},
            onCategorySelect = {},
            onSortOrderChange = {},
            onResetFilters = {},
            onRetry = {},
            onLoadMore = {},
            onReauthorize = {},
            onAddReceiptClick = {},
            onReceiptClick = {},
            onPrevMonthClick = {},
            onNextMonthClick = {},
            onPeriodClick = {},
            onProfileClick = {}
        )
    }
}
