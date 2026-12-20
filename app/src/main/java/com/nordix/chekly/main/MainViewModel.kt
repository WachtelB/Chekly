package com.nordix.chekly.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.R
import com.nordix.chekly.data.MONTHS_PER_YEAR
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptItem
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.data.receiptDateFormat
import com.nordix.chekly.data.SelectedPeriod
import com.nordix.chekly.data.selectableHistoryYears
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.UUID

private const val KEY_TAB = "saved_tab_name"
private const val KEY_MONTH_INDEX = "saved_month_index"
private const val KEY_YEAR = "saved_year"

class MainViewModel(
    private val application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    init {
        ReceiptRepository.loadSavedReceipts(application)
    }

    private val initialTab = savedStateHandle.get<String>(KEY_TAB)
        ?.let { runCatching { AppTab.valueOf(it) }.getOrNull() }
        ?: AppTab.HOME
    private val defaultPeriod = SelectedPeriod()
    private val initialMonth = savedStateHandle.get<Int>(KEY_MONTH_INDEX) ?: defaultPeriod.monthIndex
    private val initialYear = savedStateHandle.get<Int>(KEY_YEAR) ?: defaultPeriod.year

    private val _uiState = MutableStateFlow(
        MainUiState(
            currentTab = initialTab,
            selectedMonthIndex = initialMonth,
            selectedYear = initialYear,
            result = evaluateResult(initialMonth, initialYear)
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        ReceiptRepository.setPeriod(initialMonth, initialYear)
        viewModelScope.launch {
            ReceiptRepository.receipts.collect {
                _uiState.update { current ->
                    current.copy(
                        result = evaluateResult(current.selectedMonthIndex, current.selectedYear)
                    )
                }
            }
        }
    }

    fun onAction(action: MainAction) {
        when (action) {
            is MainAction.TabSelected -> selectTab(action.tab)
            MainAction.SeeAllClick -> selectTab(AppTab.HISTORY)
            MainAction.AddReceiptClick -> selectTab(AppTab.ADD)
            is MainAction.SaveReceipt -> saveReceipt(action)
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
                val months = application.resources.getStringArray(R.array.month_names)
                val monthIndex = action.monthIndex.takeIf { it in months.indices } ?: months.indices.first
                val year = action.year.coerceIn(selectableHistoryYears)
                updatePeriod(
                    monthIndex = monthIndex,
                    year = year,
                    userMessage = application.getString(R.string.home_period_selected, months[monthIndex], year)
                )
            }
            is MainAction.ReceiptClicked -> {
                val receipt = ReceiptRepository.getReceiptById(action.receiptId)
                val shopTitle = receipt?.shopName ?: application.getString(R.string.receipt_id_label, action.receiptId)
                _uiState.update {
                    it.copy(userMessage = application.getString(R.string.home_receipt_shop, shopTitle))
                }
            }
            MainAction.Retry -> {
                updatePeriod(
                    monthIndex = defaultPeriod.monthIndex,
                    year = defaultPeriod.year,
                    userMessage = application.getString(R.string.home_data_refreshed)
                )
                selectTab(AppTab.HOME)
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

    private fun saveReceipt(action: MainAction.SaveReceipt) {
        val today = Calendar.getInstance()
        val id = UUID.randomUUID().toString()
        val app = getApplication<Application>()
        val receipt = Receipt(
            id = id,
            shopName = action.shopName,
            shopAddress = "",
            category = action.category,
            dateText = receiptDateFormat().format(today.time),
            monthIndex = today.get(Calendar.MONTH),
            year = today.get(Calendar.YEAR),
            items = listOf(ReceiptItem(id, app.getString(R.string.receipt_manual_total), 1, action.amountRub)),
            photoUri = action.photoUri
        )
        if (!ReceiptRepository.addReceipt(receipt)) {
            _uiState.update { it.copy(userMessage = app.getString(R.string.receipt_photo_save_error)) }
            return
        }

        updatePeriod(receipt.monthIndex, receipt.year)
        selectTab(AppTab.HOME)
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
                result = evaluateResult(monthIndex, year),
                userMessage = userMessage ?: current.userMessage
            )
        }
    }

    private fun evaluateResult(monthIndex: Int, year: Int): MainResult {
        return when (SelectedPeriod(monthIndex, year)) {
            SelectedPeriod.demoLoading -> MainResult.Loading
            SelectedPeriod.demoFailure -> MainResult.Error(R.string.home_demo_period_error)
            else -> {
                val monthReceipts = ReceiptRepository.receipts.value.filter {
                    it.monthIndex == monthIndex && it.year == year
                }
                if (monthReceipts.isEmpty()) {
                    MainResult.Empty
                } else {
                    val categories = calculateCategoryExpenses(monthReceipts)
                    MainResult.Content(receipts = monthReceipts, categories = categories)
                }
            }
        }
    }
}
