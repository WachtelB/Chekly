package com.nordix.chekly.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import java.util.Calendar

@Immutable
@Serializable
data class Receipt(
    val id: String,
    val shopName: String,
    val shopAddress: String,
    val category: String,
    val dateText: String,
    val monthIndex: Int = Calendar.OCTOBER,
    val year: Int = SelectedPeriod.DEMO_YEAR,
    val items: List<ReceiptItem> = emptyList()
) {
    val amountRub: Long
        get() = items.sumOf { it.totalRub }
}
