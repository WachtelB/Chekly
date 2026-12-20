package com.nordix.chekly.history.edit

import androidx.compose.runtime.Immutable
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.error.ReceiptRequestError

@Immutable
internal sealed interface ReceiptEditUiState {
    data object Loading : ReceiptEditUiState
    data class LoadError(val error: ReceiptRequestError) : ReceiptEditUiState

    data class Ready(
        val receipt: Receipt,
        val draft: ReceiptDraft,
        val save: ReceiptSaveState = ReceiptSaveState.Idle,
        val savedPhotoUri: String? = null
    ) : ReceiptEditUiState {
        val hasUnsavedChanges: Boolean get() = draft != receipt.toDraft()

        val photoUri: String?
            get() = when (val change = draft.photoChange) {
                ReceiptPhotoChange.Unchanged -> savedPhotoUri
                ReceiptPhotoChange.Remove -> null
                is ReceiptPhotoChange.Replace -> change.uri
            }
    }
}
