package com.nordix.chekly.history

import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.SelectedPeriod
import com.nordix.chekly.data.matchesQuery
import com.nordix.chekly.data.normalizeForSearch
import com.nordix.chekly.data.sortedForHistory

internal data class SavedHistory(val period: SelectedPeriod, val receipts: List<Receipt>)

internal suspend fun HistoryUiState.withSavedHistory(saved: SavedHistory?): HistoryUiState {
    if (saved?.period != SelectedPeriod(selectedMonthIndex, selectedYear)) return this
    val receipts = saved.receipts
    if (receipts.isEmpty()) return this

    return when (val current = result) {
        HistoryListResult.Loading -> showSavedReceipts(receipts, SavedReceiptsNotice(null))
        is HistoryListResult.Error -> showSavedReceipts(receipts, SavedReceiptsNotice(current.error))
        is HistoryListResult.Content -> {
            val byId = receipts.associateBy { it.id }
            copy(result = current.copy(receipts = current.receipts.map { receipt ->
                byId[receipt.id]?.takeIf { it.version >= receipt.version } ?: receipt
            }))
        }
        else -> this
    }
}

private suspend fun HistoryUiState.showSavedReceipts(
    receipts: List<Receipt>,
    notice: SavedReceiptsNotice
): HistoryUiState {
    val categoryReceipts = receipts.filter { selectedCategory == null || it.category == selectedCategory }
    val normalizedQuery = query.normalizeForSearch()
    val matching = categoryReceipts.filter { it.matchesQuery(normalizedQuery) }.sortedForHistory(sortOrder)
    val savedResult = if (matching.isEmpty()) {
        HistoryListResult.EmptySearch(normalizedQuery, selectedCategory)
    } else {
        HistoryListResult.Content(
            receipts = matching,
            totalSpentRub = categoryReceipts.sumOf { it.amountRub },
            limits = null,
            limitsError = null
        )
    }
    return copy(result = savedResult, savedReceipts = notice)
}
