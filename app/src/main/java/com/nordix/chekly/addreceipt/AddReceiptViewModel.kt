package com.nordix.chekly.addreceipt

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.nordix.chekly.main.MainAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val KEY_SHOP_NAME = "receipt_shop_name"
private const val KEY_CATEGORY = "receipt_category"
private const val KEY_AMOUNT = "receipt_amount"
private const val KEY_PHOTO_URI = "receipt_photo_uri"
private const val KEY_PERMISSION_DENIED = "receipt_permission_denied"
private const val KEY_PHOTO_STEP = "receipt_photo_step"

internal class AddReceiptViewModel(
    private val savedStateHandle: SavedStateHandle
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
        updateState(updated)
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
        updateState(state.copy(photoUri = uri ?: state.photoUri, photoStep = ReceiptPhotoStep.Idle))
    }

    fun saveAction(): MainAction.SaveReceipt? {
        val state = _uiState.value
        if (!state.canSave) return null
        return MainAction.SaveReceipt(
            shopName = state.shopName.trim(),
            category = state.category.trim(),
            amountRub = state.amountRub ?: return null,
            photoUri = state.photoUri
        )
    }

    fun reset() {
        updateState(AddReceiptUiState())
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
}
