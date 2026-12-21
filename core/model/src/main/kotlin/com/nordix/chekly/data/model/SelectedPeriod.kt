package com.nordix.chekly.data.model

import java.util.Calendar
import kotlinx.serialization.Serializable

const val MONTHS_PER_YEAR = 12

@Serializable
data class SelectedPeriod(
    val monthIndex: Int = Calendar.OCTOBER,
    val year: Int = 2026
) {
    companion object {
        fun current(calendar: Calendar = Calendar.getInstance()) =
            SelectedPeriod(calendar.get(Calendar.MONTH), calendar.get(Calendar.YEAR))
    }
}
