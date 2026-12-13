package com.nordix.chekly.budget

import androidx.annotation.StringRes
import com.nordix.chekly.data.model.ReceiptCategory
import com.nordix.chekly.data.model.SelectedPeriod

internal const val MAX_MONTHLY_LIMIT_RUB = 1_000_000_000L

internal data class BudgetLimitEditor(
    val period: SelectedPeriod,
    val category: ReceiptCategory,
    val amount: String,
    val canSelectCategory: Boolean,
    val canRemove: Boolean = false,
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null
)
