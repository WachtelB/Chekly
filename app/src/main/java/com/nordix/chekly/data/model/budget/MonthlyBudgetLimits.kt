package com.nordix.chekly.data.model.budget

import androidx.compose.runtime.Immutable
import com.nordix.chekly.data.model.ReceiptCategory

@Immutable
data class MonthlyBudgetLimits(
    val totalLimitRub: Long,
    val byCategory: Map<ReceiptCategory, Long>
)
