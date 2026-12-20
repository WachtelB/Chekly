package com.nordix.chekly.data.repository

import com.nordix.chekly.data.model.SelectedPeriod
import kotlinx.coroutines.flow.StateFlow

interface PeriodRepository {
    val selectedPeriod: StateFlow<SelectedPeriod>

    fun setPeriod(monthIndex: Int, year: Int)
}
