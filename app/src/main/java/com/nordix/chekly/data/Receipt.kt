package com.nordix.chekly.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat

internal fun receiptDateFormat(): SimpleDateFormat =
    SimpleDateFormat("d MMM yyyy, HH:mm", russianLocale).apply { isLenient = false }

@Immutable
@Serializable
data class Receipt(
    val id: String,
    val shopName: String,
    val shopAddress: String,
    val category: String,
    val dateText: String,
    val monthIndex: Int = 9,
    val year: Int = 2026,
    val items: List<ReceiptItem> = emptyList(),
    val version: Long = 1L,
    val purchasedAt: String? = null
) {
    val amountRub: Long
        get() = items.sumOf { it.totalRub }
}
