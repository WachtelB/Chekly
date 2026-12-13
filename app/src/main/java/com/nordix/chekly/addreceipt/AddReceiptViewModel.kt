package com.nordix.chekly.addreceipt

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nordix.chekly.CheklyApplication
import com.nordix.chekly.R
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptItem
import com.nordix.chekly.data.model.ReceiptRequestError
import com.nordix.chekly.data.model.ReceiptRequestException
import com.nordix.chekly.data.model.receiptDateFormat
import com.nordix.chekly.data.repository.ReceiptPhotoRepository
import com.nordix.chekly.data.repository.ReceiptRepository
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val KEY_SHOP_NAME = "receipt_shop_name"
private const val KEY_CATEGORY = "receipt_category"
private const val KEY_AMOUNT = "receipt_amount"
private const val KEY_PHOTO_URI = "receipt_photo_uri"
private const val KEY_PERMISSION_DENIED = "receipt_permission_denied"
private const val KEY_PHOTO_STEP = "receipt_photo_step"
private const val KEY_RECEIPT_ID = "receipt_id"
private const val KEY_PURCHASE_DATE = "receipt_purchase_date"
private const val PURCHASE_DATE_PATTERN = "yyyy-MM-dd'T'HH:mm:ss"

internal class AddReceiptViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val receipts: ReceiptRepository,
    private val photos: ReceiptPhotoRepository,
    private val manualTotal: String,
    private val onTokenChanged: (String) -> Unit
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        AddReceiptUiState(
            shopName = savedStateHandle[KEY_SHOP_NAME] ?: "",
            category = savedStateHandle[KEY_CATEGORY] ?: "",
            amount = savedStateHandle[KEY_AMOUNT] ?: "",
            photoUri = savedStateHandle[KEY_PHOTO_URI],
            photoPermissionDenied = savedStateHandle[KEY_PERMISSION_DENIED] ?: false,
            photoStep = savedStateHandle.get<String>(KEY_PHOTO_STEP)
                ?.let(ReceiptPhotoStep::valueOf) ?: ReceiptPhotoStep.Idle
        )
    )
    val uiState: StateFlow<AddReceiptUiState> = _uiState.asStateFlow()

    fun onAction(action: AddReceiptAction) {
        val state = _uiState.value
        if (state.isSaving) return
        val updated = when (action) {
            is AddReceiptAction.ShopNameChanged -> state.copy(shopName = action.value)
            is AddReceiptAction.CategoryChanged -> state.copy(category = action.value)
            is AddReceiptAction.AmountChanged -> state.copy(amount = action.value)
            AddReceiptAction.PickPhoto -> {
                if (state.photoStep != ReceiptPhotoStep.Idle) return
                state.copy(photoStep = ReceiptPhotoStep.CheckPermission)
            }
            AddReceiptAction.RemovePhoto -> state.copy(photoUri = null)
        }
        updateState(updated.copy(photoSaveError = false))
    }

    fun onPermissionChecked(granted: Boolean) {
        val state = _uiState.value
        if (state.photoStep != ReceiptPhotoStep.CheckPermission) return
        updateState(
            state.copy(
                photoPermissionDenied = false,
                photoStep = if (granted) ReceiptPhotoStep.OpenPicker else ReceiptPhotoStep.RequestPermission
            )
        )
    }

    fun onPhotoRequestLaunched() {
        val state = _uiState.value
        val waitingStep = when (state.photoStep) {
            ReceiptPhotoStep.RequestPermission -> ReceiptPhotoStep.WaitingForPermission
            ReceiptPhotoStep.OpenPicker -> ReceiptPhotoStep.WaitingForPhoto
            else -> return
        }
        updateState(state.copy(photoStep = waitingStep))
    }

    fun onPermissionResult(granted: Boolean) {
        val state = _uiState.value
        if (state.photoStep != ReceiptPhotoStep.WaitingForPermission) return
        updateState(
            state.copy(
                photoPermissionDenied = !granted,
                photoStep = if (granted) ReceiptPhotoStep.OpenPicker else ReceiptPhotoStep.Idle
            )
        )
    }

    fun onPhotoPicked(uri: String?) {
        val state = _uiState.value
        if (state.photoStep != ReceiptPhotoStep.WaitingForPhoto) return
        updateState(state.copy(photoUri = uri ?: state.photoUri, photoStep = ReceiptPhotoStep.Idle, photoSaveError = false))
    }

    fun save() {
        val state = _uiState.value
        val amount = state.amountRub ?: return
        if (!state.canSave) return
        val receipt = buildReceipt(state, amount)
        val ready = state.copy(saveError = null, photoSaveError = false)
        updateState(ready.copy(isSaving = true))
        viewModelScope.launch {
            try {
                photos.save(receipt.id, state.photoUri)
            } catch (_: IOException) {
                updateState(ready.copy(photoSaveError = true))
                return@launch
            } catch (_: SecurityException) {
                updateState(ready.copy(photoSaveError = true))
                return@launch
            }

            try {
                val saved = receipts.createReceipt(receipt)
                updateState(ready.copy(savedReceipt = saved))
            } catch (failure: IOException) {
                val error = (failure as? ReceiptRequestException)?.error ?: ReceiptRequestError.Unavailable
                updateState(ready.copy(saveError = error))
            }
        }
    }

    fun updateToken(token: String) {
        onTokenChanged(token)
        updateState(_uiState.value.copy(saveError = null))
    }

    fun reset() {
        savedStateHandle.remove<String>(KEY_RECEIPT_ID)
        savedStateHandle.remove<Long>(KEY_PURCHASE_DATE)
        updateState(AddReceiptUiState())
    }

    private fun buildReceipt(state: AddReceiptUiState, amount: Long): Receipt {
        val id = savedStateHandle.get<String>(KEY_RECEIPT_ID) ?: UUID.randomUUID().toString()
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = savedStateHandle.get<Long>(KEY_PURCHASE_DATE) ?: calendar.timeInMillis
        savedStateHandle[KEY_RECEIPT_ID] = id
        savedStateHandle[KEY_PURCHASE_DATE] = calendar.timeInMillis

        return Receipt(
            id = id,
            shopName = state.shopName.trim(),
            shopAddress = "",
            category = state.category.trim(),
            dateText = receiptDateFormat().format(calendar.time),
            monthIndex = calendar.get(Calendar.MONTH),
            year = calendar.get(Calendar.YEAR),
            items = listOf(ReceiptItem(id, manualTotal, 1, amount)),
            purchasedAt = SimpleDateFormat(PURCHASE_DATE_PATTERN, Locale.US).format(calendar.time)
        )
    }

    private fun updateState(state: AddReceiptUiState) {
        savedStateHandle[KEY_SHOP_NAME] = state.shopName
        savedStateHandle[KEY_CATEGORY] = state.category
        savedStateHandle[KEY_AMOUNT] = state.amount
        savedStateHandle[KEY_PHOTO_URI] = state.photoUri
        savedStateHandle[KEY_PERMISSION_DENIED] = state.photoPermissionDenied
        savedStateHandle[KEY_PHOTO_STEP] = state.photoStep.name
        _uiState.value = state
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as CheklyApplication
                AddReceiptViewModel(
                    createSavedStateHandle(),
                    application.receipts,
                    application.receiptPhotos,
                    application.getString(R.string.receipt_manual_total),
                    application::updateHistoryToken
                )
            }
        }
    }
}
