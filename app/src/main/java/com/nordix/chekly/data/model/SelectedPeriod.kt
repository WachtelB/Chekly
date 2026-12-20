package com.nordix.chekly.data.model

import androidx.compose.runtime.Immutable
import java.util.Calendar
import kotlinx.serialization.Serializable

internal const val MONTHS_PER_YEAR = 12

@Immutable
@Serializable
data class SelectedPeriod(
    val monthIndex: Int = Calendar.OCTOBER,
    val year: Int = 2026
) {
    companion object {
        internal fun current(calendar: Calendar = Calendar.getInstance()) =
            SelectedPeriod(calendar.get(Calendar.MONTH), calendar.get(Calendar.YEAR))
    }
}
