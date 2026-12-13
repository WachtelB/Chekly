package com.nordix.chekly.addreceipt

import androidx.compose.runtime.Immutable
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptRequestError

@Immutable
internal data class AddReceiptUiState(
    val shopName: String = "",
    val category: String = "",
    val amount: String = "",
    val photoUri: String? = null,
    val photoPermissionDenied: Boolean = false,
    val photoStep: ReceiptPhotoStep = ReceiptPhotoStep.Idle,
    val isSaving: Boolean = false,
    val savedReceipt: Receipt? = null,
    val saveError: ReceiptRequestError? = null,
    val photoSaveError: Boolean = false
) {
    val amountRub: Long?
        get() = amount.trim().toLongOrNull()?.takeIf { it > 0 }

    val canSave: Boolean
        get() = shopName.isNotBlank() && category.isNotBlank() && amountRub != null &&
                !isSaving && photoStep == ReceiptPhotoStep.Idle
}

internal enum class ReceiptPhotoStep {
    Idle,
    CheckPermission,
    RequestPermission,
    WaitingForPermission,
    OpenPicker,
    WaitingForPhoto
}
