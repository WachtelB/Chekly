package com.nordix.chekly.history.edit

import androidx.compose.runtime.Immutable
import com.nordix.chekly.data.model.Receipt
import kotlinx.serialization.Serializable

@Immutable
@Serializable
internal data class ReceiptDraft(
    val id: String,
    val shopName: String,
    val shopAddress: String,
    val category: String,
    val items: List<EditableReceiptItem>,
    val version: Long,
    val photoChange: ReceiptPhotoChange = ReceiptPhotoChange.Unchanged
) {
    val totalAmountRub: Long get() = items.sumOf { it.subtotalRub }
}

internal fun Receipt.toDraft() = ReceiptDraft(
    id = id,
    shopName = shopName,
    shopAddress = shopAddress,
    category = category,
    items = items.map { EditableReceiptItem(it.id, it.name, it.quantity.toString(), it.priceRub.toString()) },
    version = version
)
