package com.nordix.chekly.history

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class EditableReceiptItem(
    val id: String,
    val name: String,
    val quantityText: String,
    val priceText: String
) {
    val subtotalRub: Long
        get() = (quantityText.toIntOrNull()?.coerceAtLeast(0) ?: 0) *
                (priceText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L)
}

@Immutable
data class ReceiptEditUiState(
    val receiptFound: Boolean = true,
    val shopName: String = "",
    val shopAddress: String = "",
    val category: String = "",
    val dateText: String = "",
    val items: List<EditableReceiptItem> = emptyList(),
    val photoUri: String? = null,
    val hasUnsavedChanges: Boolean = false,
    @StringRes val errorRes: Int? = null
) {
    val totalAmountRub: Long
        get() = items.sumOf { it.subtotalRub }
}
