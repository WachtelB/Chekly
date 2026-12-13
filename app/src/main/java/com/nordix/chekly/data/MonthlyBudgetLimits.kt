package com.nordix.chekly.data

import androidx.compose.runtime.Immutable

@Immutable
data class MonthlyBudgetLimits(
    val totalLimitRub: Long,
    val byCategory: Map<ReceiptCategory, Long>
)
