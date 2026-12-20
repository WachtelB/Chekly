package com.nordix.chekly.budget

import androidx.annotation.StringRes
import com.nordix.chekly.R
import com.nordix.chekly.data.model.SelectedPeriod
import java.util.Calendar

internal enum class BudgetRange(@StringRes val nameRes: Int) {
    WEEK(R.string.budget_week),
    MONTH(R.string.budget_month),
    YEAR(R.string.budget_year)
}

private const val DAYS_PER_WEEK = 7

internal fun SelectedPeriod.weeksInMonth(): List<IntRange> {
    val calendar = Calendar.getInstance().apply {
        clear()
        set(year, monthIndex, 1)
    }
    val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    val offset = (calendar.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY).mod(DAYS_PER_WEEK)
    return (1..daysInMonth).groupBy { (it + offset - 1) / DAYS_PER_WEEK }
        .values.map { it.first()..it.last() }
}
