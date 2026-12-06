package com.nordix.chekly.history

import androidx.compose.runtime.Immutable
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptItem
import com.nordix.chekly.data.ReceiptRequestError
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

@Immutable
@Serializable
internal data class ReceiptDraft(
    val id: String,
    val shopName: String,
    val shopAddress: String,
    val category: String,
    val items: List<EditableReceiptItem>,
    val version: Long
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

@Immutable
internal sealed interface ReceiptEditUiState {
    data object Loading : ReceiptEditUiState
    data class LoadError(val error: ReceiptRequestError) : ReceiptEditUiState

    data class Ready(
        val receipt: Receipt,
        val draft: ReceiptDraft,
        val save: ReceiptSaveState = ReceiptSaveState.Idle
    ) : ReceiptEditUiState {
        val hasUnsavedChanges: Boolean get() = draft != receipt.toDraft()
    }
}

@Immutable
internal sealed interface ReceiptSaveState {
    data object Idle : ReceiptSaveState
    data object Saving : ReceiptSaveState
    data class InvalidInput(val message: String) : ReceiptSaveState
    data class Failed(val error: ReceiptRequestError) : ReceiptSaveState
    data class Conflict(val loadError: ReceiptRequestError? = null) : ReceiptSaveState
    data object LoadingLatest : ReceiptSaveState
    data class ReviewLatest(val receipt: Receipt) : ReceiptSaveState

    val isBusy: Boolean get() = this == Saving || this == LoadingLatest
}
