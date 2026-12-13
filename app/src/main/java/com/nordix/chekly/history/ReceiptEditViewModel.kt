package com.nordix.chekly.history

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.nordix.chekly.data.ReceiptItem
import com.nordix.chekly.data.ReceiptRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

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
    val errorText: String? = null
) {
    val totalAmountRub: Long
        get() = items.sumOf { it.subtotalRub }
}

class ReceiptEditViewModel(
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private var initializedId: String? = null
    private val _uiState = MutableStateFlow(ReceiptEditUiState())
    val uiState: StateFlow<ReceiptEditUiState> = _uiState.asStateFlow()

    fun init(receiptId: String) {
        if (initializedId == receiptId) return
        initializedId = receiptId

        val receipt = ReceiptRepository.getReceiptById(receiptId)
        if (receipt == null) {
            _uiState.value = ReceiptEditUiState(receiptFound = false)
            return
        }

        val savedItemsJson = savedStateHandle.get<String>("edit_items_json_$receiptId")
        val initialItems = savedItemsJson?.let {
            runCatching { Json.decodeFromString<List<EditableReceiptItem>>(it) }.getOrNull()
        } ?: receipt.items.map {
            EditableReceiptItem(
                id = it.id,
                name = it.name,
                quantityText = it.quantity.toString(),
                priceText = it.priceRub.toString()
            )
        }

        val savedShop = savedStateHandle["edit_shop_$receiptId"] ?: receipt.shopName
        val savedAddress = savedStateHandle["edit_addr_$receiptId"] ?: receipt.shopAddress
        val savedCategory = savedStateHandle["edit_cat_$receiptId"] ?: receipt.category
        val savedDate = savedStateHandle["edit_date_$receiptId"] ?: receipt.dateText
        val savedDirty = savedStateHandle["edit_dirty_$receiptId"] ?: false
        val photoKey = "edit_photo_$receiptId"
        val savedPhoto = if (savedStateHandle.contains(photoKey)) savedStateHandle.get<String>(photoKey) else receipt.photoUri

        _uiState.value = ReceiptEditUiState(
            receiptFound = true,
            shopName = savedShop,
            shopAddress = savedAddress,
            category = savedCategory,
            dateText = savedDate,
            items = initialItems,
            photoUri = savedPhoto,
            hasUnsavedChanges = savedDirty
        )
    }

    private fun saveItemsToHandle(receiptId: String, items: List<EditableReceiptItem>) {
        savedStateHandle["edit_items_json_$receiptId"] = Json.encodeToString(items)
        savedStateHandle["edit_dirty_$receiptId"] = true
    }

    fun onShopNameChange(receiptId: String, value: String) {
        savedStateHandle["edit_shop_$receiptId"] = value
        savedStateHandle["edit_dirty_$receiptId"] = true
        _uiState.update { it.copy(shopName = value, hasUnsavedChanges = true, errorText = null) }
    }

    fun onAddressChange(receiptId: String, value: String) {
        savedStateHandle["edit_addr_$receiptId"] = value
        savedStateHandle["edit_dirty_$receiptId"] = true
        _uiState.update { it.copy(shopAddress = value, hasUnsavedChanges = true) }
    }

    fun onCategoryChange(receiptId: String, value: String) {
        savedStateHandle["edit_cat_$receiptId"] = value
        savedStateHandle["edit_dirty_$receiptId"] = true
        _uiState.update { it.copy(category = value, hasUnsavedChanges = true) }
    }

    fun onItemChange(
        receiptId: String,
        itemId: String,
        name: String,
        quantity: String,
        price: String
    ) {
        _uiState.update { current ->
            val updatedItems = current.items.map { item ->
                if (item.id == itemId) {
                    item.copy(name = name, quantityText = quantity, priceText = price)
                } else item
            }
            saveItemsToHandle(receiptId, updatedItems)
            current.copy(items = updatedItems, hasUnsavedChanges = true, errorText = null)
        }
    }

    fun onAddItem(receiptId: String) {
        _uiState.update { current ->
            val newItem = EditableReceiptItem(
                id = "${receiptId}_${System.currentTimeMillis()}",
                name = "",
                quantityText = "1",
                priceText = ""
            )
            val updatedItems = current.items + newItem
            saveItemsToHandle(receiptId, updatedItems)
            current.copy(items = updatedItems, hasUnsavedChanges = true)
        }
    }

    fun onRemoveItem(receiptId: String, itemId: String) {
        _uiState.update { current ->
            if (current.items.size <= 1) return@update current
            val updatedItems = current.items.filterNot { it.id == itemId }
            saveItemsToHandle(receiptId, updatedItems)
            current.copy(items = updatedItems, hasUnsavedChanges = true)
        }
    }

    fun onPhotoChange(receiptId: String, photoUri: String?) {
        if (_uiState.value.photoUri == photoUri) return
        savedStateHandle["edit_photo_$receiptId"] = photoUri
        savedStateHandle["edit_dirty_$receiptId"] = true
        _uiState.update { it.copy(photoUri = photoUri, hasUnsavedChanges = true, errorText = null) }
    }

    fun discardDraft(receiptId: String) {
        for (field in listOf("shop", "addr", "cat", "date", "items_json", "photo", "dirty")) {
            savedStateHandle.remove<Any>("edit_${field}_$receiptId")
        }
        initializedId = null
    }

    fun saveReceipt(receiptId: String, photoSaveError: String, onSaved: () -> Unit) {
        val current = _uiState.value
        if (current.shopName.isBlank()) {
            _uiState.update { it.copy(errorText = "Укажите название магазина") }
            return
        }

        val validItems = current.items.mapNotNull { item ->
            val qty = item.quantityText.toIntOrNull()
            val price = item.priceText.toLongOrNull()
            if (item.name.isNotBlank() && qty != null && qty > 0 && price != null && price > 0) {
                ReceiptItem(
                    id = item.id,
                    name = item.name.trim(),
                    quantity = qty,
                    priceRub = price
                )
            } else null
        }

        if (validItems.size != current.items.size || validItems.isEmpty()) {
            _uiState.update {
                it.copy(errorText = "Проверьте все позиции: укажите название, количество > 0 и цену > 0 ₽")
            }
            return
        }

        val saved = ReceiptRepository.updateReceipt(
            id = receiptId,
            shopName = current.shopName,
            shopAddress = current.shopAddress,
            category = current.category,
            dateText = current.dateText,
            items = validItems,
            photoUri = current.photoUri
        )
        if (!saved) {
            _uiState.update { it.copy(errorText = photoSaveError) }
            return
        }
        discardDraft(receiptId)
        onSaved()
    }
}
