package com.nordix.chekly

import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.repository.PeriodRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class FakePeriodRepository(initial: SelectedPeriod = SelectedPeriod()) : PeriodRepository {
    private val period = MutableStateFlow(initial)
    override val selectedPeriod = period.asStateFlow()

    override fun setPeriod(monthIndex: Int, year: Int) {
        period.value = SelectedPeriod(monthIndex, year)
    }
}
