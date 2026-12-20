package com.nordix.chekly.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.nordix.chekly.R
import com.nordix.chekly.data.ReceiptItem
import com.nordix.chekly.data.ReceiptRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json

private const val KEY_ITEMS_PREFIX = "edit_items_json_"
private const val KEY_SHOP_PREFIX = "edit_shop_"
private const val KEY_ADDRESS_PREFIX = "edit_addr_"
private const val KEY_CATEGORY_PREFIX = "edit_cat_"
private const val KEY_DATE_PREFIX = "edit_date_"
private const val KEY_PHOTO_PREFIX = "edit_photo_"
private const val KEY_DIRTY_PREFIX = "edit_dirty_"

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

        val savedItemsJson = savedStateHandle.get<String>("${KEY_ITEMS_PREFIX}$receiptId")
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

        val savedShop = savedStateHandle["${KEY_SHOP_PREFIX}$receiptId"] ?: receipt.shopName
        val savedAddress = savedStateHandle["${KEY_ADDRESS_PREFIX}$receiptId"] ?: receipt.shopAddress
        val savedCategory = savedStateHandle["${KEY_CATEGORY_PREFIX}$receiptId"] ?: receipt.category
        val savedDate = savedStateHandle["${KEY_DATE_PREFIX}$receiptId"] ?: receipt.dateText
        val photoKey = "${KEY_PHOTO_PREFIX}$receiptId"
        val savedPhoto = if (savedStateHandle.contains(photoKey)) savedStateHandle.get<String>(photoKey) else receipt.photoUri
        val savedDirty = savedStateHandle["${KEY_DIRTY_PREFIX}$receiptId"] ?: false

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
        savedStateHandle["${KEY_ITEMS_PREFIX}$receiptId"] = Json.encodeToString(items)
        savedStateHandle["${KEY_DIRTY_PREFIX}$receiptId"] = true
    }

    fun onShopNameChange(receiptId: String, value: String) {
        savedStateHandle["${KEY_SHOP_PREFIX}$receiptId"] = value
        savedStateHandle["${KEY_DIRTY_PREFIX}$receiptId"] = true
        _uiState.update { it.copy(shopName = value, hasUnsavedChanges = true, errorRes = null) }
    }

    fun onAddressChange(receiptId: String, value: String) {
        savedStateHandle["${KEY_ADDRESS_PREFIX}$receiptId"] = value
        savedStateHandle["${KEY_DIRTY_PREFIX}$receiptId"] = true
        _uiState.update { it.copy(shopAddress = value, hasUnsavedChanges = true) }
    }

    fun onCategoryChange(receiptId: String, value: String) {
        savedStateHandle["${KEY_CATEGORY_PREFIX}$receiptId"] = value
        savedStateHandle["${KEY_DIRTY_PREFIX}$receiptId"] = true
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
            current.copy(items = updatedItems, hasUnsavedChanges = true, errorRes = null)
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
        savedStateHandle["${KEY_PHOTO_PREFIX}$receiptId"] = photoUri
        savedStateHandle["${KEY_DIRTY_PREFIX}$receiptId"] = true
        _uiState.update { it.copy(photoUri = photoUri, hasUnsavedChanges = true, errorRes = null) }
    }

    fun discardDraft(receiptId: String) {
        val prefixes = listOf(
            KEY_SHOP_PREFIX, KEY_ADDRESS_PREFIX, KEY_CATEGORY_PREFIX, KEY_DATE_PREFIX,
            KEY_ITEMS_PREFIX, KEY_PHOTO_PREFIX, KEY_DIRTY_PREFIX
        )
        prefixes.forEach { savedStateHandle.remove<Any>("$it$receiptId") }
        initializedId = null
    }

    fun saveReceipt(receiptId: String, onSaved: () -> Unit) {
        val current = _uiState.value
        if (current.shopName.isBlank()) {
            _uiState.update { it.copy(errorRes = R.string.receipt_shop_required) }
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
                it.copy(errorRes = R.string.receipt_items_invalid)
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
            _uiState.update { it.copy(errorRes = R.string.receipt_photo_save_error) }
            return
        }
        discardDraft(receiptId)
        onSaved()
    }
}
