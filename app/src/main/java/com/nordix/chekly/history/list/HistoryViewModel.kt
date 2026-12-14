package com.nordix.chekly.history.list

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nordix.chekly.CheklyApplication
import com.nordix.chekly.data.model.search.HistorySync
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.search.freshForMillis
import com.nordix.chekly.data.model.search.normalizeForSearch
import com.nordix.chekly.data.repository.BudgetLimitsRepository
import com.nordix.chekly.data.repository.HistorySettingsRepository
import com.nordix.chekly.data.repository.PeriodRepository
import com.nordix.chekly.data.repository.ReceiptRepository
import com.nordix.chekly.sync.ReceiptSyncScheduler
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext

private const val KEY_QUERY = "history_search_query"
private const val KEY_CATEGORY = "history_selected_category"
private const val KEY_SORT_ORDER = "history_sort_order"

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class HistoryViewModel internal constructor(
    private val savedStateHandle: SavedStateHandle,
    private val receipts: ReceiptRepository,
    private val periods: PeriodRepository,
    private val budgetLimits: BudgetLimitsRepository,
    private val settings: HistorySettingsRepository,
    private val onTokenChanged: (String) -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
    private val networkAvailable: Flow<Boolean> = flowOf(true),
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val syncScheduler: ReceiptSyncScheduler? = null
) : ViewModel() {

    internal val canSyncInBackground = syncScheduler != null
    internal val backgroundSync = syncScheduler?.state ?: flowOf(null)

    internal fun syncReceipts() {
        syncScheduler?.requestSync()
    }

    internal fun cancelReceiptSync() {
        syncScheduler?.cancelSync()
    }

    private val queryFlow = savedStateHandle.getStateFlow(KEY_QUERY, "")
    private val categoryFlow = savedStateHandle.getStateFlow<String?>(KEY_CATEGORY, null)
    private val savedSortOrder = savedStateHandle.getStateFlow(KEY_SORT_ORDER, ReceiptSortOrder.BY_DATE_DESC)
    private val sortSaveFailed = MutableStateFlow(false)
    private val refreshRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val retryBlocked = MutableStateFlow(false)
    private var retryTimer: Job? = null
    private val pageRequests = Channel<HistoryUiState>()

    private val debouncedQuery = queryFlow
        .map { it.normalizeForSearch() }
        .debounce(300.milliseconds)
        .distinctUntilChanged()

    private val searchParams = combine(
        periods.selectedPeriod,
        debouncedQuery,
        categoryFlow,
        settings.sortOrder
    ) { period, query, category, sortOrder ->
        val simulateLimitsError = query == "limit_error" || query == "лимит_ошибка"
        HistorySearchParams(
            period = period,
            normalizedQuery = query,
            category = category,
            sortOrder = sortOrder,
            simulateLimitsError = simulateLimitsError
        )
    }

    private val searchStates = searchParams.flatMapLatest { params ->
        val invalidations = receipts.observeSync(params.period, params.category, params.sortOrder)
            .map { it?.invalidated == true }.distinctUntilChanged().filter { it }
        val refreshes = merge(
            receipts.automaticHistoryRefreshes(params, now), refreshRequests.map { true },
            invalidations, budgetLimits.updates.drop(1).map { false }
        )
        val refreshStates = networkAvailable.flatMapLatest { online ->
            if (online) refreshes.flatMapLatest { refreshHistory(params, it) } else receipts.offlineHistory(params)
        }
        combine(receipts.observeForPeriod(params.period), refreshStates, receipts.observeSyncStatuses()) { local, refresh, statuses ->
            withContext(defaultDispatcher) { params.toUiState(local, refresh, now(), statuses) }
        }
    }.onStart { emit(currentLoadingState()) }

    val uiState: StateFlow<HistoryUiState> = combine(queryFlow, searchStates, retryBlocked, sortSaveFailed) { query, state, blocked, sortFailed ->
        state.copy(query = query, retryBlocked = blocked, sortSaveFailed = sortFailed)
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
        viewModelScope.launch {
            sortSaveFailed.value = try {
                settings.saveSortOrder(sortOrder)
                savedStateHandle[KEY_SORT_ORDER] = sortOrder
                false
            } catch (_: IOException) {
                true
            }
        }
    }

    fun onRetry() {
        if (!retryBlocked.value && !uiState.value.refreshing) refreshRequests.tryEmit(Unit)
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
        val period = periods.selectedPeriod.value
        return HistoryUiState(
            query = queryFlow.value,
            selectedCategory = categoryFlow.value,
            sortOrder = savedSortOrder.value,
            selectedMonthIndex = period.monthIndex,
            selectedYear = period.year,
            refreshing = true
        )
    }

    private fun refreshHistory(params: HistorySearchParams, force: Boolean) = flow<HistoryRefreshState> {
        val lastSync = receipts.readSync(params.period, params.category, params.sortOrder)
        val fresh = params.canUseCachedPage && lastSync.freshForMillis(now()) > 0L
        emit(HistoryRefreshState.Loading(lastSync))
        retryBlocked.first { !it }
        var refresh = try {
            loadHistory(params, lastSync.takeIf { fresh && !force })
        } catch (error: IOException) {
            emit(HistoryRefreshState.Failed(handleRequestError(error), lastSync))
            return@flow
        }
        emit(refresh)
        val loadedCursors = mutableSetOf<String>()
        while (true) {
            val cursor = refresh.page.nextCursor ?: break
            val request = pageRequests.receive()
            val requestedPage = request.result as? HistoryListResult.Content
            if (requestedPage?.nextCursor != cursor || requestedPage.nextPage != refresh.nextPage ||
                !params.matches(request) || retryBlocked.value
            ) continue

            emit(refresh.copy(nextPage = HistoryNextPage.Loading))
            refresh = loadNextPage(params, refresh, cursor, loadedCursors)
            emit(refresh)
        }
    }

    private suspend fun loadHistory(params: HistorySearchParams, cached: HistorySync?): HistoryRefreshState.Ready = supervisorScope {
        val receiptsDeferred = async {
            cached?.page ?: loadReceipts(params)
        }
        val limitsDeferred = async {
            budgetLimits.loadMonthlyLimits(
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

        val syncedAt = cached?.syncedAtMillis ?: if (params.canUseCachedPage) {
            receipts.readSync(params.period, params.category, params.sortOrder)?.syncedAtMillis
        } else {
            now()
        }
        HistoryRefreshState.Ready(search, limits, syncedAt)
    }

    private suspend fun loadNextPage(
        params: HistorySearchParams,
        refresh: HistoryRefreshState.Ready,
        cursor: String,
        loadedCursors: MutableSet<String>
    ): HistoryRefreshState.Ready = try {
        val page = loadReceipts(params, cursor)
        if (page.nextCursor?.let { it == cursor || it in loadedCursors } == true) {
            throw ReceiptRequestException(ReceiptRequestError.InvalidData)
        }
        loadedCursors.add(cursor)
        refresh.copy(
            page = refresh.page.copy(nextCursor = page.nextCursor),
            nextPage = HistoryNextPage.Idle
        )
    } catch (error: IOException) {
        refresh.copy(nextPage = HistoryNextPage.Error(handleRequestError(error)))
    }

    private suspend fun loadReceipts(params: HistorySearchParams, cursor: String? = null) =
        receipts.refreshPage(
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
            retryTimer?.cancel()
            retryTimer = viewModelScope.launch {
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
                    receipts = application.receipts,
                    periods = application.periods,
                    budgetLimits = application.budgetLimits,
                    settings = application.historySettings,
                    onTokenChanged = application::updateHistoryToken,
                    networkAvailable = application.historyOnline,
                    syncScheduler = application.receiptSyncScheduler
                )
            }
        }
    }
}
