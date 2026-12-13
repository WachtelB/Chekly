package com.nordix.chekly.main

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.CheklyApplication
import com.nordix.chekly.data.MONTHS_PER_YEAR
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.data.ReceiptRequestError
import com.nordix.chekly.data.ReceiptRequestException
import com.nordix.chekly.data.ReceiptsDataSource
import com.nordix.chekly.data.SelectedPeriod
import com.nordix.chekly.data.loadMonthReceipts
import com.nordix.chekly.main.components.allMonths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

private const val KEY_TAB = "saved_tab_name"
private const val KEY_MONTH_INDEX = "saved_month_index"
private const val KEY_YEAR = "saved_year"

class MainViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val receipts: ReceiptsDataSource,
    private val onTokenChanged: (String) -> Unit
) : ViewModel() {

    private val initialTab = savedStateHandle.get<String>(KEY_TAB)
        ?.let { runCatching { AppTab.valueOf(it) }.getOrNull() }
        ?: AppTab.HOME
    private val defaultPeriod = SelectedPeriod()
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
        ReceiptRepository.setPeriod(initialMonth, initialYear)
        viewModelScope.launch {
            val tab = uiState.map { it.currentTab }.distinctUntilChanged()
            combine(ReceiptRepository.selectedPeriod, ReceiptRepository.receipts, tab, reload) { period, _, tab, _ ->
                period.takeIf { tab == AppTab.HOME }
            }.collectLatest { period ->
                if (period != null) loadReceipts(period)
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
        ReceiptRepository.setPeriod(monthIndex, year)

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

    private suspend fun loadReceipts(period: SelectedPeriod) {
        _uiState.update { it.copy(result = MainResult.Loading) }
        val result = try {
            val month = receipts.loadMonthReceipts(period)
            if (month.isEmpty()) MainResult.Empty else MainResult.Content(month, calculateCategoryExpenses(month))
        } catch (error: IOException) {
            MainResult.Error((error as? ReceiptRequestException)?.error ?: ReceiptRequestError.Unavailable)
        }
        _uiState.update { it.copy(result = result) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as CheklyApplication
                MainViewModel(createSavedStateHandle(), application.receipts, application::updateHistoryToken)
            }
        }
    }
}
