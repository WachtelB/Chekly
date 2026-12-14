package com.nordix.chekly.data.model

import androidx.compose.runtime.Immutable
import com.nordix.chekly.data.model.search.russianLocale
import java.text.SimpleDateFormat
import kotlinx.serialization.Serializable

internal const val MAX_RECEIPT_AMOUNT_RUB = 1_000_000_000L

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
