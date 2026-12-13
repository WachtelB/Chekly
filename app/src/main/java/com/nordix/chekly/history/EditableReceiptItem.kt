package com.nordix.chekly.history

import androidx.compose.runtime.Immutable
import com.nordix.chekly.data.model.ReceiptItem
import kotlinx.serialization.Serializable

@Immutable
@Serializable
internal data class EditableReceiptItem(
    val id: String,
    val name: String,
    val quantityText: String,
    val priceText: String
) {
    val subtotalRub: Long
        get() = (quantityText.toIntOrNull()?.coerceAtLeast(0) ?: 0) *
                (priceText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L)

    fun toReceiptItem(): ReceiptItem? {
        val quantity = quantityText.toIntOrNull() ?: return null
        val price = priceText.toLongOrNull() ?: return null
        if (name.isBlank() || quantity <= 0 || price <= 0) return null
        return ReceiptItem(id, name.trim(), quantity, price)
    }
}
