package com.nordix.chekly.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import java.util.Calendar

internal val selectableHistoryYears = 1970..2100
internal const val MONTHS_PER_YEAR = 12

@Immutable
@Serializable
data class SelectedPeriod(
    val monthIndex: Int = Calendar.OCTOBER,
    val year: Int = DEMO_YEAR
) {
    companion object {
        internal const val DEMO_YEAR = 2026
        internal val demoLoading = SelectedPeriod(Calendar.SEPTEMBER, DEMO_YEAR)
        internal val demoFailure = SelectedPeriod(Calendar.AUGUST, DEMO_YEAR)
    }
}
