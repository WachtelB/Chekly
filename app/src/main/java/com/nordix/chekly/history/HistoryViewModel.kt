package com.nordix.chekly.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.R
import com.nordix.chekly.data.BudgetLimitsDataSource
import com.nordix.chekly.data.BudgetLimitsRepository
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.data.ReceiptSearchException
import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.ReceiptsDataSource
import com.nordix.chekly.data.SelectedPeriod
import com.nordix.chekly.data.normalizeForSearch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.supervisorScope
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val KEY_QUERY = "history_search_query"
private const val KEY_CATEGORY = "history_selected_category"
private const val KEY_SORT_ORDER = "history_sort_order"
private val searchDebounce = 300.milliseconds
private val historySubscriptionTimeout = 5.seconds
private val demoLimitsErrorQueries = setOf("limit_error", "лимит_ошибка")

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class HistoryViewModel @JvmOverloads constructor(
    private val savedStateHandle: SavedStateHandle,
    private val receiptsDataSource: ReceiptsDataSource = ReceiptRepository,
    private val budgetLimitsDataSource: BudgetLimitsDataSource = BudgetLimitsRepository
) : ViewModel() {

    private val queryFlow = savedStateHandle.getStateFlow(KEY_QUERY, "")
    private val categoryFlow = savedStateHandle.getStateFlow<String?>(KEY_CATEGORY, null)
    private val sortOrderFlow = savedStateHandle.getStateFlow(KEY_SORT_ORDER, ReceiptSortOrder.BY_DATE_DESC)
    private val retryTrigger = MutableStateFlow(0)

    private val debouncedQuery = queryFlow
        .map { it.normalizeForSearch() }
        .debounce(searchDebounce)
        .distinctUntilChanged()

    private val periods = combine(
        ReceiptRepository.selectedPeriod,
        ReceiptRepository.receipts,
        budgetLimitsDataSource.updates
    ) { period, _, _ -> period }

    private val searchParams = combine(
        periods,
        debouncedQuery,
        categoryFlow,
        sortOrderFlow,
        retryTrigger
    ) { period, query, category, sortOrder, _ ->
        val simulateLimitsError = query in demoLimitsErrorQueries
        HistorySearchParams(
            period = period,
            normalizedQuery = if (simulateLimitsError) "" else query,
            category = category,
            sortOrder = sortOrder,
            simulateLimitsError = simulateLimitsError
        )
    }

    private val searchStates = searchParams.flatMapLatest { params ->
        val loading = HistoryUiState(
            selectedCategory = params.category,
            sortOrder = params.sortOrder,
            selectedMonthIndex = params.period.monthIndex,
            selectedYear = params.period.year
        )
        flow {
            emit(loading)
            emit(loading.copy(result = loadHistory(params)))
        }.catch { error ->
            if (error !is IOException) throw error
            val messageRes = when ((error as? ReceiptSearchException)?.reason) {
                ReceiptSearchException.Reason.FILTER -> R.string.history_search_error
                ReceiptSearchException.Reason.PERIOD -> R.string.history_demo_period_error
                null -> R.string.history_load_error
            }
            emit(loading.copy(result = HistoryListResult.Error(messageRes)))
        }
    }.onStart { emit(currentLoadingState()) }

    val uiState: StateFlow<HistoryUiState> = combine(queryFlow, searchStates) { query, state ->
        state.copy(query = query)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(historySubscriptionTimeout),
        initialValue = currentLoadingState()
    )

    fun onQueryChange(newQuery: String) {
        savedStateHandle[KEY_QUERY] = newQuery
    }

    fun onCategoryToggle(category: String?) {
        val current = categoryFlow.value
        savedStateHandle[KEY_CATEGORY] = if (current == category) null else category
    }

    fun onSortOrderChange(sortOrder: ReceiptSortOrder) {
        savedStateHandle[KEY_SORT_ORDER] = sortOrder
    }

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }

    fun onResetFilters() {
        savedStateHandle[KEY_QUERY] = ""
        savedStateHandle[KEY_CATEGORY] = null
    }

    private fun currentLoadingState(): HistoryUiState {
        val period = ReceiptRepository.selectedPeriod.value
        return HistoryUiState(
            query = queryFlow.value,
            selectedCategory = categoryFlow.value,
            sortOrder = sortOrderFlow.value,
            selectedMonthIndex = period.monthIndex,
            selectedYear = period.year
        )
    }

    private suspend fun loadHistory(params: HistorySearchParams): HistoryListResult = supervisorScope {
        val receiptsDeferred = async {
            receiptsDataSource.searchReceipts(
                period = params.period,
                query = params.normalizedQuery,
                category = params.category,
                sortOrder = params.sortOrder
            )
        }
        val limitsDeferred = async {
            budgetLimitsDataSource.loadMonthlyLimits(
                monthIndex = params.period.monthIndex,
                year = params.period.year,
                simulateError = params.simulateLimitsError
            )
        }

        val search = receiptsDeferred.await()
        val limits = try {
            limitsDeferred.await()
        } catch (_: IOException) {
            null
        }

        when {
            !search.hasAnyInPeriod -> HistoryListResult.Empty
            search.receipts.isEmpty() -> HistoryListResult.EmptySearch(params.normalizedQuery, params.category)
            else -> HistoryListResult.Content(
                receipts = search.receipts,
                totalSpentRub = search.totalSpentRub,
                limits = limits,
                limitsErrorRes = if (limits == null) R.string.history_limits_error else null
            )
        }
    }

    private data class HistorySearchParams(
        val period: SelectedPeriod,
        val normalizedQuery: String,
        val category: String?,
        val sortOrder: ReceiptSortOrder,
        val simulateLimitsError: Boolean
    )
}
