package com.nordix.chekly.history.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nordix.chekly.CheklyApplication
import com.nordix.chekly.R
import com.nordix.chekly.data.model.MAX_RECEIPT_AMOUNT_RUB
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.repository.ReceiptPhotoRepository
import com.nordix.chekly.data.repository.ReceiptRepository
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val KEY_DRAFT = "receipt_edit_draft"

internal class ReceiptEditViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val receipts: ReceiptRepository,
    private val photos: ReceiptPhotoRepository,
    private val onTokenChanged: (String) -> Unit = {}
) : ViewModel() {
    private val _uiState = MutableStateFlow<ReceiptEditUiState>(ReceiptEditUiState.Loading)
    val uiState = _uiState.asStateFlow()

    private var loadedId: String? = null
    private var loadJob: Job? = null

    fun openReceipt(id: String) {
        if (loadedId != id) loadReceipt(id)
    }

    fun loadReceipt(id: String) {
        loadedId = id
        loadJob?.cancel()
        _uiState.value = ReceiptEditUiState.Loading
        loadJob = viewModelScope.launch {
            try {
                val receipt = receipts.loadReceipt(id)
                _uiState.value = ReceiptEditUiState.Ready(
                    receipt,
                    restoreDraft(receipt),
                    savedPhotoUri = photos.find(id)
                )
            } catch (failure: IOException) {
                val error = (failure as? ReceiptRequestException)?.error ?: ReceiptRequestError.Unavailable
                _uiState.value = ReceiptEditUiState.LoadError(error)
            }
        }
    }

    fun updateToken(token: String) = onTokenChanged(token)

    fun onShopNameChange(value: String) = edit { it.copy(shopName = value) }

    fun onAddressChange(value: String) = edit { it.copy(shopAddress = value) }

    fun onCategoryChange(value: String) = edit { it.copy(category = value) }

    fun onPhotoChange(uri: String?) {
        val state = _uiState.value as? ReceiptEditUiState.Ready ?: return
        val change = when {
            uri == state.savedPhotoUri -> ReceiptPhotoChange.Unchanged
            uri == null -> ReceiptPhotoChange.Remove
            else -> ReceiptPhotoChange.Replace(uri)
        }
        edit { it.copy(photoChange = change) }
    }

    fun onItemChange(itemId: String, name: String, quantity: String, price: String) = edit { draft ->
        draft.copy(items = draft.items.map { item ->
            if (item.id == itemId) item.copy(name = name, quantityText = quantity, priceText = price) else item
        })
    }

    fun onAddItem() = edit { draft ->
        draft.copy(items = draft.items + EditableReceiptItem(UUID.randomUUID().toString(), "", "1", ""))
    }

    fun onRemoveItem(itemId: String) = edit { draft ->
        if (draft.items.size <= 1) draft else draft.copy(items = draft.items.filterNot { it.id == itemId })
    }

    fun discardDraft() {
        savedStateHandle.remove<String>(KEY_DRAFT)
    }

    fun saveReceipt(onSaved: () -> Unit) {
        val state = _uiState.value as? ReceiptEditUiState.Ready ?: return
        if (state.save.isBusy || state.save is ReceiptSaveState.Conflict || state.save is ReceiptSaveState.ReviewLatest) return
        val draft = state.draft
        val photoOnly = draft.photoChange != ReceiptPhotoChange.Unchanged &&
            draft.copy(photoChange = ReceiptPhotoChange.Unchanged) == state.receipt.toDraft()
        val change = if (photoOnly) {
            null
        } else {
            editedReceipt(state) ?: return
        }

        _uiState.value = state.copy(save = ReceiptSaveState.Saving)
        viewModelScope.launch {
            val saved = try {
                if (change == null) state.receipt else receipts.saveReceipt(change)
            } catch (failure: IOException) {
                val error = (failure as? ReceiptRequestException)?.error ?: ReceiptRequestError.Unavailable
                val result = if (error == ReceiptRequestError.Conflict) ReceiptSaveState.Conflict()
                else ReceiptSaveState.Failed(error)
                _uiState.value = state.copy(save = result)
                return@launch
            }

            val savedState = state.copy(receipt = saved, draft = saved.toDraft().copy(photoChange = draft.photoChange))
            storeDraft(savedState)
            if (!applyPhotoChange(saved.id, draft.photoChange)) {
                _uiState.value = savedState.copy(save = ReceiptSaveState.PhotoFailed)
                return@launch
            }

            discardDraft()
            _uiState.value = ReceiptEditUiState.Ready(saved, saved.toDraft(), savedPhotoUri = photos.find(saved.id))
            onSaved()
        }
    }

    private fun editedReceipt(state: ReceiptEditUiState.Ready): Receipt? {
        val draft = state.draft
        if (draft.shopName.isBlank()) {
            _uiState.value = state.copy(save = ReceiptSaveState.InvalidInput(R.string.receipt_shop_required))
            return null
        }

        val items = draft.items.mapNotNull { it.toReceiptItem() }
        if (items.size != draft.items.size || items.isEmpty()) {
            _uiState.value = state.copy(save = ReceiptSaveState.InvalidInput(R.string.receipt_items_invalid))
            return null
        }

        if (items.sumOf { it.totalRub } > MAX_RECEIPT_AMOUNT_RUB) {
            _uiState.value = state.copy(save = ReceiptSaveState.InvalidInput(R.string.receipt_amount_invalid))
            return null
        }

        return state.receipt.copy(
            shopName = draft.shopName.trim(),
            shopAddress = draft.shopAddress.trim(),
            category = draft.category.trim(),
            items = items,
            version = draft.version
        )
    }

    private suspend fun applyPhotoChange(id: String, change: ReceiptPhotoChange): Boolean = try {
        when (change) {
            ReceiptPhotoChange.Unchanged -> Unit
            ReceiptPhotoChange.Remove -> photos.save(id, null)
            is ReceiptPhotoChange.Replace -> photos.save(id, change.uri)
        }
        true
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }

    fun loadLatest() {
        val state = _uiState.value as? ReceiptEditUiState.Ready ?: return
        if (state.save !is ReceiptSaveState.Conflict) return
        _uiState.value = state.copy(save = ReceiptSaveState.LoadingLatest)
        viewModelScope.launch {
            try {
                val latest = receipts.loadReceipt(state.receipt.id)
                _uiState.value = state.copy(save = ReceiptSaveState.ReviewLatest(latest))
            } catch (failure: IOException) {
                val error = (failure as? ReceiptRequestException)?.error ?: ReceiptRequestError.Unavailable
                _uiState.value = state.copy(save = ReceiptSaveState.Conflict(error))
            }
        }
    }

    fun dismissLatest() {
        val state = _uiState.value as? ReceiptEditUiState.Ready ?: return
        if (state.save is ReceiptSaveState.ReviewLatest) _uiState.value = state.copy(save = ReceiptSaveState.Conflict())
    }

    fun resolveConflict(keepDraft: Boolean) {
        val state = _uiState.value as? ReceiptEditUiState.Ready ?: return
        val latest = (state.save as? ReceiptSaveState.ReviewLatest)?.receipt ?: return
        val draft = if (keepDraft) state.draft.copy(version = latest.version) else latest.toDraft()
        val resolved = state.copy(receipt = latest, draft = draft, save = ReceiptSaveState.Idle)
        storeDraft(resolved)
        _uiState.value = resolved
    }

    private fun edit(change: (ReceiptDraft) -> ReceiptDraft) {
        val state = _uiState.value as? ReceiptEditUiState.Ready ?: return
        if (state.save.isBusy || state.save is ReceiptSaveState.ReviewLatest) return
        val save = if (state.save is ReceiptSaveState.Conflict) state.save else ReceiptSaveState.Idle
        val updated = state.copy(draft = change(state.draft), save = save)
        storeDraft(updated)
        _uiState.value = updated
    }

    private fun storeDraft(state: ReceiptEditUiState.Ready) {
        if (state.hasUnsavedChanges) savedStateHandle[KEY_DRAFT] = Json.encodeToString(state.draft)
        else discardDraft()
    }

    private fun restoreDraft(receipt: Receipt): ReceiptDraft {
        val stored = savedStateHandle.get<String>(KEY_DRAFT)?.let { decode<ReceiptDraft>(it) }
        if (stored?.id == receipt.id) return stored

        val draft = receipt.toDraft()
        val id = receipt.id
        if (savedStateHandle.remove<Boolean>("edit_dirty_$id") != true) return draft
        val legacy = draft.copy(
            shopName = savedStateHandle.remove<String>("edit_shop_$id") ?: draft.shopName,
            shopAddress = savedStateHandle.remove<String>("edit_addr_$id") ?: draft.shopAddress,
            category = savedStateHandle.remove<String>("edit_cat_$id") ?: draft.category,
            items = savedStateHandle.remove<String>("edit_items_json_$id")?.let { decode<List<EditableReceiptItem>>(it) } ?: draft.items,
            version = 1L
        )
        storeDraft(ReceiptEditUiState.Ready(receipt, legacy))
        return legacy
    }

    private inline fun <reified T> decode(value: String): T? = try {
        Json.decodeFromString<T>(value)
    } catch (_: SerializationException) {
        null
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as CheklyApplication
                ReceiptEditViewModel(
                    createSavedStateHandle(),
                    application.receipts,
                    application.receiptPhotos,
                    application::updateHistoryToken
                )
            }
        }
    }
}
