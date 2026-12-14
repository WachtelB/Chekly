package com.nordix.chekly.history.edit

import androidx.compose.runtime.Immutable
import com.nordix.chekly.data.model.MAX_RECEIPT_AMOUNT_RUB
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
        get() {
            val quantity = quantityText.toIntOrNull() ?: return 0L
            val price = priceText.toLongOrNull() ?: return 0L
            return if (validAmount(quantity, price)) quantity * price else 0L
        }

    fun toReceiptItem(): ReceiptItem? {
        val quantity = quantityText.toIntOrNull() ?: return null
        val price = priceText.toLongOrNull() ?: return null
        if (name.isBlank() || !validAmount(quantity, price)) return null
        return ReceiptItem(id, name.trim(), quantity, price)
    }

    private fun validAmount(quantity: Int, price: Long): Boolean =
        quantity > 0 && price in 1..(MAX_RECEIPT_AMOUNT_RUB / quantity)
}
