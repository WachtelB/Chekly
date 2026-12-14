package com.nordix.chekly.data.repository.impl

import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.repository.PeriodRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class InMemoryPeriodRepository(initialPeriod: SelectedPeriod = SelectedPeriod.current()) :
    PeriodRepository {
    private val period = MutableStateFlow(initialPeriod)
    override val selectedPeriod = period.asStateFlow()

    override fun setPeriod(monthIndex: Int, year: Int) {
        period.value = SelectedPeriod(monthIndex, year)
    }
}
