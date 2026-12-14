package com.nordix.chekly.history.list

import com.nordix.chekly.data.model.search.HistorySync
import com.nordix.chekly.data.model.budget.MonthlyBudgetLimits
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.data.model.search.ReceiptPage
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.sync.ReceiptSyncStatus
import com.nordix.chekly.data.model.search.freshForMillis
import com.nordix.chekly.data.model.search.matchesQuery
import com.nordix.chekly.data.model.search.sortedForHistory

internal sealed interface HistoryRefreshState {
    data class Loading(val sync: HistorySync?) : HistoryRefreshState

    data class Ready(
        val page: ReceiptPage,
        val limits: MonthlyBudgetLimits?,
        val syncedAtMillis: Long?,
        val nextPage: HistoryNextPage = HistoryNextPage.Idle
    ) : HistoryRefreshState

    data class Failed(val error: ReceiptRequestError, val lastSync: HistorySync?) : HistoryRefreshState
}

internal suspend fun HistorySearchParams.toUiState(
    receipts: List<Receipt>,
    refresh: HistoryRefreshState,
    now: Long,
    statuses: Map<String, ReceiptSyncStatus> = emptyMap()
): HistoryUiState {
    val lastSync = when (refresh) {
        is HistoryRefreshState.Loading -> refresh.sync?.syncedAtMillis
        is HistoryRefreshState.Ready -> refresh.syncedAtMillis
        is HistoryRefreshState.Failed -> refresh.lastSync?.syncedAtMillis
    }
    val syncStatus = receipts.mapNotNull { statuses[it.id] }.maxOrNull() ?: ReceiptSyncStatus.Synced
    val state = HistoryUiState(
        selectedCategory = category,
        sortOrder = sortOrder,
        selectedMonthIndex = period.monthIndex,
        selectedYear = period.year,
        lastSyncedAtMillis = lastSync,
        syncStatus = syncStatus,
        refreshing = refresh is HistoryRefreshState.Loading
    )
    val ready = refresh as? HistoryRefreshState.Ready
    val failure = refresh as? HistoryRefreshState.Failed
    if (receipts.isEmpty() && ready == null) {
        val result = when (val error = failure?.error) {
            null -> HistoryListResult.Loading
            ReceiptRequestError.Offline -> HistoryListResult.Offline
            else -> HistoryListResult.Error(error)
        }
        return state.copy(result = result)
    }

    val categoryReceipts = receipts.filter { category == null || ReceiptCategory.matches(it.category, category) }
    val matching = categoryReceipts.filter { it.matchesQuery(searchQuery) }.sortedForHistory(sortOrder)
    if (refresh is HistoryRefreshState.Loading && matching.isEmpty()) return state

    val nextCursor = ready?.page?.nextCursor
    val totalSpent = ready?.page?.totalSpentRub?.takeIf { syncStatus == ReceiptSyncStatus.Synced }
        ?: categoryReceipts.sumOf { it.amountRub }
    val result = when {
        matching.isNotEmpty() || nextCursor != null -> HistoryListResult.Content(
            receipts = matching,
            totalSpentRub = totalSpent,
            limits = ready?.limits,
            limitsLoadFailed = ready != null && ready.limits == null,
            nextCursor = nextCursor,
            nextPage = ready?.nextPage ?: HistoryNextPage.Idle
        )
        receipts.isEmpty() && ready?.page?.hasAnyInPeriod != true -> HistoryListResult.Empty
        else -> HistoryListResult.EmptySearch(searchQuery, category)
    }
    val notice = when (refresh) {
        is HistoryRefreshState.Loading -> SavedReceiptsNotice(null, refresh.sync.freshForMillis(now) == 0L)
        is HistoryRefreshState.Failed -> SavedReceiptsNotice(refresh.error, stale = true)
        is HistoryRefreshState.Ready -> null
    }
    return state.copy(result = result, savedReceipts = notice)
}
