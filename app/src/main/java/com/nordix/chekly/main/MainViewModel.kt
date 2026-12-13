package com.nordix.chekly.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.R
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptItem
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.main.components.allMonths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Calendar
import java.util.UUID

private const val KEY_TAB = "saved_tab_name"
private const val KEY_MONTH_INDEX = "saved_month_index"
private const val KEY_YEAR = "saved_year"

class MainViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    init {
        ReceiptRepository.loadSavedReceipts(application)
    }

    private val initialTab = savedStateHandle.get<String>(KEY_TAB)
        ?.let { runCatching { AppTab.valueOf(it) }.getOrNull() }
        ?: AppTab.HOME
    private val initialMonth = savedStateHandle.get<Int>(KEY_MONTH_INDEX) ?: 9
    private val initialYear = savedStateHandle.get<Int>(KEY_YEAR) ?: 2026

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
                val monthIndex = allMonths.indexOf(action.monthName).takeIf { it >= 0 } ?: 0
                val year = action.year.coerceIn(1970, 2100)
                updatePeriod(
                    monthIndex = monthIndex,
                    year = year,
                    userMessage = "Выбран период: ${allMonths[monthIndex]} $year"
                )
            }
            is MainAction.ReceiptClicked -> {
                val receipt = ReceiptRepository.getReceiptById(action.receiptId)
                val shopTitle = receipt?.shopName ?: "ID ${action.receiptId}"
                _uiState.update {
                    it.copy(userMessage = "Чек из магазина «$shopTitle»")
                }
            }
            MainAction.Retry -> {
                updatePeriod(
                    monthIndex = 9,
                    year = 2026,
                    userMessage = "Данные успешно обновлены"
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
            dateText = DateFormat.getDateInstance(DateFormat.MEDIUM).format(today.time),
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
        val totalMonths = current.selectedYear * 12 + current.selectedMonthIndex + delta
        val newYear = totalMonths / 12
        val newMonth = totalMonths.mod(12)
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
        return when {
            monthIndex == 8 && year == 2026 -> MainResult.Loading
            monthIndex == 7 && year == 2026 -> MainResult.Error(
                message = "Не удалось загрузить чеки за август 2026."
            )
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
