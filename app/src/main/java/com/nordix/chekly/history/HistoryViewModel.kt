package com.nordix.chekly.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.CheklyApplication
import com.nordix.chekly.data.BudgetLimitsDataSource
import com.nordix.chekly.data.BudgetLimitsRepository
import com.nordix.chekly.data.ReceiptCache
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.data.ReceiptRequestError
import com.nordix.chekly.data.ReceiptRequestException
import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.ReceiptsDataSource
import com.nordix.chekly.data.normalizeForSearch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val KEY_QUERY = "history_search_query"
private const val KEY_CATEGORY = "history_selected_category"
private const val KEY_SORT_ORDER = "history_sort_order"

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val receiptsDataSource: ReceiptsDataSource,
    private val budgetLimitsDataSource: BudgetLimitsDataSource = BudgetLimitsRepository,
    private val onTokenChanged: (String) -> Unit = {},
    receiptCache: ReceiptCache? = null
) : ViewModel() {

    private val queryFlow = savedStateHandle.getStateFlow(KEY_QUERY, "")
    private val categoryFlow = savedStateHandle.getStateFlow<String?>(KEY_CATEGORY, null)
    private val sortOrderFlow = savedStateHandle.getStateFlow(KEY_SORT_ORDER, ReceiptSortOrder.BY_DATE_DESC)
    private val retryTrigger = MutableStateFlow(0)
    private val retryBlocked = MutableStateFlow(false)
    private val pageRequests = Channel<HistoryUiState>()

    private val debouncedQuery = queryFlow
        .map { it.normalizeForSearch() }
        .debounce(300.milliseconds)
        .distinctUntilChanged()

    private val periods = combine(ReceiptRepository.selectedPeriod, ReceiptRepository.receipts) { period, _ ->
        period
    }

    private val searchParams = combine(
        periods,
        debouncedQuery,
        categoryFlow,
        sortOrderFlow,
        retryTrigger
    ) { period, query, category, sortOrder, retryTick ->
        val simulateLimitsError = query == "limit_error" || query == "лимит_ошибка"
        HistorySearchParams(
            period = period,
            normalizedQuery = query,
            category = category,
            sortOrder = sortOrder,
            simulateLimitsError = simulateLimitsError,
            retryTick = retryTick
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
            retryBlocked.first { !it }
            val first = loadHistory(params)
            emit(loading.copy(result = first))
            if (first !is HistoryListResult.Content) return@flow

            var content: HistoryListResult.Content = first
            val loadedCursors = mutableSetOf<String>()
            while (true) {
                val cursor = content.nextCursor ?: break
                val request = pageRequests.receive()
                val requestedPage = request.result as? HistoryListResult.Content
                if (requestedPage?.nextCursor != cursor || requestedPage.nextPage != content.nextPage ||
                    !params.matches(request) || retryBlocked.value
                ) continue

                emit(loading.copy(result = content.copy(nextPage = HistoryNextPage.Loading)))
                content = loadNextPage(params, content, cursor, loadedCursors)
                emit(loading.copy(result = content))
            }
        }.catch { error ->
            if (error !is IOException) throw error
            emit(loading.copy(result = HistoryListResult.Error(handleRequestError(error))))
        }
    }.onStart { emit(currentLoadingState()) }

    private val savedHistory = ReceiptRepository.selectedPeriod.flatMapLatest { period ->
        receiptCache?.observeForPeriod(period)?.map { SavedHistory(period, it) } ?: flowOf(null)
    }

    val uiState: StateFlow<HistoryUiState> = combine(queryFlow, searchStates, retryBlocked, savedHistory) { query, state, blocked, saved ->
        state.copy(query = query, retryBlocked = blocked).withSavedHistory(saved)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5.seconds),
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
        if (!retryBlocked.value) retryTrigger.update { it + 1 }
    }

    fun onLoadMore() {
        val state = uiState.value
        val content = state.result as? HistoryListResult.Content ?: return
        if (content.nextCursor != null && content.nextPage != HistoryNextPage.Loading && !retryBlocked.value) {
            pageRequests.trySend(state)
        }
    }

    fun onReauthorize(token: String) {
        onTokenChanged(token)
        val state = uiState.value
        if (state.savedReceipts?.error == ReceiptRequestError.Unauthorized) {
            onRetry()
            return
        }
        when (val result = state.result) {
            HistoryListResult.Error(ReceiptRequestError.Unauthorized) -> onRetry()
            is HistoryListResult.Content -> {
                if (result.nextPage == HistoryNextPage.Error(ReceiptRequestError.Unauthorized)) onLoadMore()
            }
            else -> Unit
        }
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
            loadReceipts(params)
        }
        val limitsDeferred = async {
            budgetLimitsDataSource.loadMonthlyLimits(
                monthIndex = params.period.monthIndex,
                year = params.period.year,
                simulateError = params.simulateLimitsError
            )
        }

        val search = try {
            receiptsDeferred.await()
        } catch (error: IOException) {
            limitsDeferred.cancel()
            throw error
        }
        val limits = try {
            limitsDeferred.await()
        } catch (_: IOException) {
            null
        }

        when {
            !search.hasAnyInPeriod -> HistoryListResult.Empty
            search.receipts.isEmpty() -> HistoryListResult.EmptySearch(params.searchQuery, params.category)
            else -> HistoryListResult.Content(
                receipts = search.receipts.distinctBy { it.id },
                totalSpentRub = search.totalSpentRub,
                limits = limits,
                limitsError = if (limits == null) "Лимиты бюджета временно недоступны" else null,
                nextCursor = search.nextCursor
            )
        }
    }

    private suspend fun loadNextPage(
        params: HistorySearchParams,
        content: HistoryListResult.Content,
        cursor: String,
        loadedCursors: MutableSet<String>
    ): HistoryListResult.Content = try {
        val page = loadReceipts(params, cursor)
        if (page.nextCursor?.let { it == cursor || it in loadedCursors } == true) {
            throw ReceiptRequestException(ReceiptRequestError.InvalidData)
        }
        loadedCursors.add(cursor)
        content.copy(
            receipts = (content.receipts + page.receipts).distinctBy { it.id },
            nextCursor = page.nextCursor,
            nextPage = HistoryNextPage.Idle
        )
    } catch (error: IOException) {
        content.copy(nextPage = HistoryNextPage.Error(handleRequestError(error)))
    }

    private suspend fun loadReceipts(params: HistorySearchParams, cursor: String? = null) =
        receiptsDataSource.searchReceipts(
            period = params.period,
            query = params.searchQuery,
            category = params.category,
            sortOrder = params.sortOrder,
            cursor = cursor
        )

    private fun handleRequestError(exception: IOException): ReceiptRequestError {
        val error = (exception as? ReceiptRequestException)?.error ?: ReceiptRequestError.Unavailable
        if (error is ReceiptRequestError.RateLimited && error.retryAfter.isPositive()) {
            retryBlocked.value = true
            viewModelScope.launch {
                delay(error.retryAfter)
                retryBlocked.value = false
            }
        }
        return error
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as CheklyApplication
                HistoryViewModel(
                    savedStateHandle = createSavedStateHandle(),
                    receiptsDataSource = application.historyReceipts,
                    onTokenChanged = application::updateHistoryToken,
                    receiptCache = application.historyCache
                )
            }
        }
    }
}
