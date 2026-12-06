package com.nordix.chekly.addreceipt

import androidx.compose.runtime.Immutable

@Immutable
internal data class AddReceiptUiState(
    val shopName: String = "",
    val category: String = "",
    val amount: String = "",
    val photoUri: String? = null,
    val photoPermissionDenied: Boolean = false,
    val photoStep: ReceiptPhotoStep = ReceiptPhotoStep.Idle
) {
    val amountRub: Long?
        get() = amount.trim().toLongOrNull()?.takeIf { it > 0 }

    val canSave: Boolean
        get() = shopName.isNotBlank() && category.isNotBlank() && amountRub != null
}

internal enum class ReceiptPhotoStep {
    Idle,
    CheckPermission,
    RequestPermission,
    WaitingForPermission,
    OpenPicker,
    WaitingForPhoto
}

