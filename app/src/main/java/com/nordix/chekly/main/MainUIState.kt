package com.nordix.chekly.main

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.nordix.chekly.challenge.Challenge
import com.nordix.chekly.challenge.sampleChallenges
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.SelectedPeriod

@Immutable
sealed interface MainResult {
    data object Loading : MainResult

    @Immutable
    data class Content(
        val receipts: List<Receipt>,
        val categories: List<CategoryExpense>
    ) : MainResult

    data object Empty : MainResult

    @Immutable
    data class Error(
        @StringRes val messageRes: Int
    ) : MainResult
}

@Immutable
data class MainUiState(
    val currentTab: AppTab = AppTab.HOME,
    val selectedMonthIndex: Int = SelectedPeriod().monthIndex,
    val selectedYear: Int = SelectedPeriod().year,
    val isMonthPickerVisible: Boolean = false,
    val result: MainResult = MainResult.Loading,
    val challenges: List<Challenge> = sampleChallenges,
    val userMessage: String? = null
)
