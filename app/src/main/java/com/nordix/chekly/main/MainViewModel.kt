package com.nordix.chekly.main

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nordix.chekly.CheklyApplication
import com.nordix.chekly.data.model.MONTHS_PER_YEAR
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.search.sortedForHistory
import com.nordix.chekly.data.repository.PeriodRepository
import com.nordix.chekly.data.repository.ReceiptRepository
import com.nordix.chekly.data.repository.impl.observeRefreshedPeriods
import com.nordix.chekly.main.components.allMonths
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val KEY_TAB = "saved_tab_name"
private const val KEY_MONTH_INDEX = "saved_month_index"
private const val KEY_YEAR = "saved_year"

class MainViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val receipts: ReceiptRepository,
    private val periods: PeriodRepository,
    private val onTokenChanged: (String) -> Unit
) : ViewModel() {

    private val initialTab = savedStateHandle.get<String>(KEY_TAB)
        ?.let { runCatching { AppTab.valueOf(it) }.getOrNull() }
        ?: AppTab.HOME
    private val defaultPeriod = periods.selectedPeriod.value
    private val initialMonth = savedStateHandle.get<Int>(KEY_MONTH_INDEX) ?: defaultPeriod.monthIndex
    private val initialYear = savedStateHandle.get<Int>(KEY_YEAR) ?: defaultPeriod.year
    private val reload = MutableStateFlow(0)

    private val _uiState = MutableStateFlow(
        MainUiState(
            currentTab = initialTab,
            selectedMonthIndex = initialMonth,
            selectedYear = initialYear
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        periods.setPeriod(initialMonth, initialYear)
        viewModelScope.launch {
            val tab = uiState.map { it.currentTab }.distinctUntilChanged()
            var appliedReload = reload.value
            combine(periods.selectedPeriod, tab, reload) { period, selectedTab, request ->
                (period to request).takeIf { selectedTab == AppTab.HOME }
            }.collectLatest { selection ->
                if (selection == null) return@collectLatest
                val (period, request) = selection
                val forceRefresh = appliedReload != request
                appliedReload = request
                loadReceipts(period, forceRefresh)
            }
        }
    }

    fun onAction(action: MainAction) {
        when (action) {
            is MainAction.TabSelected -> selectTab(action.tab)
            MainAction.SeeAllClick -> selectTab(AppTab.HISTORY)
            MainAction.AddReceiptClick -> selectTab(AppTab.ADD)
            MainAction.ProfileClick -> selectTab(AppTab.CHALLENGES)

            MainAction.PrevMonthClick -> shiftMonth(delta = -1)
            MainAction.NextMonthClick -> shiftMonth(delta = 1)

            MainAction.OpenMonthPicker -> {
                _uiState.update { it.copy(isMonthPickerVisible = true) }
            }
            MainAction.DismissMonthPicker -> {
                _uiState.update { it.copy(isMonthPickerVisible = false) }
            }
            is MainAction.SelectPeriod -> {
                val monthIndex = allMonths.indexOf(action.monthName).takeIf { it >= 0 } ?: 0
                val year = action.year.coerceIn(1970, 2100)
                updatePeriod(
                    monthIndex = monthIndex,
                    year = year,
                    userMessage = "Выбран период: ${allMonths[monthIndex]} $year"
                )
            }
            is MainAction.ReceiptClicked -> {
                val receipt = (_uiState.value.result as? MainResult.Content)
                    ?.receipts?.find { it.id == action.receiptId }
                val shopTitle = receipt?.shopName ?: "ID ${action.receiptId}"
                _uiState.update {
                    it.copy(userMessage = "Чек из магазина «$shopTitle»")
                }
            }
            is MainAction.Reauthorize -> {
                onTokenChanged(action.token)
                reload.update { it + 1 }
            }
            is MainAction.ReceiptAdded -> {
                updatePeriod(action.monthIndex, action.year)
                selectTab(AppTab.HOME)
            }
            MainAction.Retry -> {
                selectTab(AppTab.HOME)
                reload.update { it + 1 }
            }
            MainAction.MessageShown -> {
                _uiState.update { it.copy(userMessage = null) }
            }
        }
    }

    private fun selectTab(tab: AppTab) {
        savedStateHandle[KEY_TAB] = tab.name
        _uiState.update { current ->
            current.copy(currentTab = tab)
        }
    }

    private fun shiftMonth(delta: Int) {
        val current = _uiState.value
        val totalMonths = current.selectedYear * MONTHS_PER_YEAR + current.selectedMonthIndex + delta
        val newYear = totalMonths / MONTHS_PER_YEAR
        val newMonth = totalMonths.mod(MONTHS_PER_YEAR)
        updatePeriod(monthIndex = newMonth, year = newYear)
    }

    private fun updatePeriod(
        monthIndex: Int,
        year: Int,
        userMessage: String? = null
    ) {
        savedStateHandle[KEY_MONTH_INDEX] = monthIndex
        savedStateHandle[KEY_YEAR] = year
        periods.setPeriod(monthIndex, year)

        _uiState.update { current ->
            current.copy(
                selectedMonthIndex = monthIndex,
                selectedYear = year,
                isMonthPickerVisible = false,
                result = if (current.selectedMonthIndex == monthIndex && current.selectedYear == year) {
                    current.result
                } else MainResult.Loading,
                userMessage = userMessage ?: current.userMessage
            )
        }
    }

    private suspend fun loadReceipts(period: SelectedPeriod, forceRefresh: Boolean) {
        _uiState.update { it.copy(result = MainResult.Loading) }
        receipts.observeRefreshedPeriods(listOf(period), forceRefresh).map { month ->
            when {
                month == null -> MainResult.Loading
                month.isEmpty() -> MainResult.Empty
                else -> MainResult.Content(
                    month.sortedForHistory(ReceiptSortOrder.BY_DATE_DESC),
                    calculateCategoryExpenses(month)
                )
            }
        }.catch { error ->
            if (error !is IOException) throw error
            val failure = (error as? ReceiptRequestException)?.error ?: ReceiptRequestError.Unavailable
            emit(MainResult.Error(failure))
        }.collect { result -> _uiState.update { it.copy(result = result) } }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as CheklyApplication
                MainViewModel(createSavedStateHandle(), application.receipts, application.periods, application::updateHistoryToken)
            }
        }
    }
}
