package com.nordix.chekly.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Calendar

private const val RECEIPT_DATE_PATTERN = "d MMM yyyy, HH:mm"

internal fun receiptDateFormat(): SimpleDateFormat =
    SimpleDateFormat(RECEIPT_DATE_PATTERN, russianLocale).apply { isLenient = false }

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
    val items: List<ReceiptItem> = emptyList(),
    val photoUri: String? = null
) {
    val amountRub: Long
        get() = items.sumOf { it.totalRub }
}
