package com.nordix.chekly.history.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nordix.chekly.R
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.sync.ReceiptSyncStatus
import com.nordix.chekly.history.list.components.BudgetLimitsCard
import com.nordix.chekly.history.list.components.HistoryPageFooter
import com.nordix.chekly.history.list.components.HistoryRefreshControls
import com.nordix.chekly.history.list.components.ReceiptSyncControls
import com.nordix.chekly.history.list.components.HistorySortMenu
import com.nordix.chekly.history.list.components.HistoryTokenDialog
import com.nordix.chekly.history.list.components.SavedReceiptsBanner
import com.nordix.chekly.history.list.components.messageResource
import com.nordix.chekly.main.MainAction
import com.nordix.chekly.main.components.CheklySearchField
import com.nordix.chekly.main.components.ReceiptCard
import com.nordix.chekly.main.components.TopHeaderBar
import com.nordix.chekly.main.states.EmptyStateView
import com.nordix.chekly.main.states.ErrorStateView
import com.nordix.chekly.main.states.LoadingStateView
import com.nordix.chekly.ui.theme.CheklyDimens

@Composable
fun HistoryListScreenContainer(
    onReceiptClick: (String) -> Unit,
    onMainAction: (MainAction) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sync by viewModel.backgroundSync.collectAsStateWithLifecycle(initialValue = null)
    HistoryListScreen(
        state = state,
        onQueryChange = viewModel::onQueryChange,
        onCategorySelect = viewModel::onCategoryToggle,
        onSortOrderChange = viewModel::onSortOrderChange,
        onResetFilters = viewModel::onResetFilters,
        onRetry = viewModel::onRetry,
        onLoadMore = viewModel::onLoadMore,
        onReauthorize = viewModel::onReauthorize,
        onAddReceiptClick = { onMainAction(MainAction.AddReceiptClick) },
        onReceiptClick = onReceiptClick,
        onPrevMonthClick = { onMainAction(MainAction.PrevMonthClick) },
        onNextMonthClick = { onMainAction(MainAction.NextMonthClick) },
        onPeriodClick = { onMainAction(MainAction.OpenMonthPicker) },
        onProfileClick = { onMainAction(MainAction.ProfileClick) },
        modifier = modifier,
        backgroundSync = if (viewModel.canSyncInBackground) {
            { ReceiptSyncControls(sync, viewModel::syncReceipts, viewModel::cancelReceiptSync) }
        } else null
    )
}

@Composable
fun HistoryListScreen(
    state: HistoryUiState,
    onQueryChange: (String) -> Unit,
    onCategorySelect: (String?) -> Unit,
    onSortOrderChange: (ReceiptSortOrder) -> Unit,
    onResetFilters: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onReauthorize: (String) -> Unit,
    onAddReceiptClick: () -> Unit,
    onReceiptClick: (String) -> Unit,
    onPrevMonthClick: () -> Unit,
    onNextMonthClick: () -> Unit,
    onPeriodClick: () -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundSync: (@Composable () -> Unit)? = null
) {
    var showTokenDialog by remember { mutableStateOf(false) }
    if (showTokenDialog) {
        HistoryTokenDialog(
            onConfirm = { token ->
                showTokenDialog = false
                onReauthorize(token)
            },
            onDismiss = { showTokenDialog = false }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopHeaderBar(
            periodText = state.periodText,
            onPrevClick = onPrevMonthClick,
            onNextClick = onNextMonthClick,
            onProfileClick = onProfileClick,
            onPeriodClick = onPeriodClick
        )

        val itemPadding = Modifier.padding(horizontal = CheklyDimens.ScreenPadding)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = CheklyDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)
        ) {
            item {
                Text(
                    text = stringResource(R.string.history_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = itemPadding
                )
            }

            item {
                CheklySearchField(
                    query = state.query,
                    onQueryChange = onQueryChange,
                    placeholderText = stringResource(R.string.history_search_placeholder),
                    modifier = itemPadding
                )
            }

            item {
                HistoryCategoryFilters(
                    categories = state.availableCategories,
                    selectedCategory = state.selectedCategory,
                    onCategorySelect = onCategorySelect
                )
            }

            item {
                HistorySortMenu(
                    sortOrder = state.sortOrder,
                    onSortOrderChange = onSortOrderChange,
                    modifier = itemPadding
                )
            }

            item { HistoryRefreshControls(state, onRetry, itemPadding) }
            if (backgroundSync != null) {
                item { Box(modifier = itemPadding) { backgroundSync() } }
            }

            state.savedReceipts?.let { saved ->
                item {
                    SavedReceiptsBanner(saved, state.retryBlocked, onRetry, { showTokenDialog = true }, itemPadding)
                }
            }

            val syncNotice = when (state.syncStatus) {
                ReceiptSyncStatus.Pending -> R.string.history_sync_pending
                ReceiptSyncStatus.Conflict -> R.string.history_sync_conflict
                ReceiptSyncStatus.Synced -> null
            }
            if (syncNotice != null) {
                item { Text(stringResource(syncNotice), modifier = itemPadding) }
            }

            when (val result = state.result) {
                HistoryListResult.Loading -> item { LoadingStateView(Modifier.fillParentMaxHeight(0.5f)) }
                HistoryListResult.Offline -> item {
                    ErrorStateView(
                        modifier = Modifier.fillParentMaxHeight(0.5f),
                        title = stringResource(R.string.history_offline_title),
                        message = stringResource(R.string.history_offline_empty),
                        buttonText = stringResource(R.string.button_retry),
                        onRetryClick = onRetry
                    )
                }
                is HistoryListResult.Error -> item {
                    val requiresToken = result.error == ReceiptRequestError.Unauthorized
                    ErrorStateView(
                        modifier = Modifier.fillParentMaxHeight(0.5f),
                        message = stringResource(result.error.messageResource()),
                        buttonText = stringResource(if (requiresToken) R.string.history_sign_in_again else R.string.button_retry),
                        buttonEnabled = !state.retryBlocked,
                        onRetryClick = if (requiresToken) ({ showTokenDialog = true }) else onRetry
                    )
                }
                HistoryListResult.Empty -> item {
                    EmptyStateView(
                        monthName = state.selectedMonth,
                        year = state.selectedYear,
                        onAddReceiptClick = onAddReceiptClick,
                        modifier = itemPadding
                    )
                }
                is HistoryListResult.EmptySearch -> item {
                    EmptySearchView(result = result, onResetFilters = onResetFilters)
                }
                is HistoryListResult.Content -> {
                    if (state.savedReceipts == null) {
                        item {
                            BudgetLimitsCard(
                                totalSpentRub = result.totalSpentRub,
                                limits = result.limits,
                                limitsLoadFailed = result.limitsLoadFailed,
                                selectedCategory = state.selectedCategory,
                                onRetry = onRetry,
                                modifier = itemPadding
                            )
                        }
                    }
                    items(items = result.receipts, key = { it.id }) { receipt ->
                        ReceiptCard(
                            receipt = receipt,
                            modifier = itemPadding.clickable { onReceiptClick(receipt.id) }
                        )
                    }
                    if (result.nextCursor != null) {
                        item {
                            HistoryPageFooter(
                                state = result.nextPage,
                                retryBlocked = state.retryBlocked,
                                onLoadMore = onLoadMore,
                                onSignIn = { showTokenDialog = true },
                                modifier = itemPadding
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryCategoryFilters(
    categories: List<String>,
    selectedCategory: String?,
    onCategorySelect: (String?) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = CheklyDimens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)
    ) {
        item {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { onCategorySelect(null) },
                label = { Text(stringResource(R.string.button_see_all)) }
            )
        }
        items(categories) { category ->
            FilterChip(
                selected = selectedCategory == category,
                onClick = { onCategorySelect(category) },
                label = { Text(category) }
            )
        }
    }
}

@Composable
private fun EmptySearchView(
    result: HistoryListResult.EmptySearch,
    onResetFilters: () -> Unit
) {
    val message = when {
        result.query.isNotBlank() -> stringResource(R.string.history_no_matches_query, result.query)
        result.selectedCategory != null -> stringResource(R.string.history_no_matches_category, result.selectedCategory)
        else -> stringResource(R.string.history_no_matches)
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(CheklyDimens.ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(CheklyDimens.SpacingSmall)
    ) {
        Text(text = message, textAlign = TextAlign.Center)
        OutlinedButton(onClick = onResetFilters) {
            Text(stringResource(R.string.history_reset_filters), textAlign = TextAlign.Center)
        }
    }
}
