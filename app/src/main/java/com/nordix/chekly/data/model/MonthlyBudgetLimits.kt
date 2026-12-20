package com.nordix.chekly.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class MonthlyBudgetLimits(
    val totalLimitRub: Long,
    val byCategory: Map<ReceiptCategory, Long>
)
