package com.nordix.chekly.history.edit

import androidx.annotation.StringRes

import androidx.compose.runtime.Immutable
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.error.ReceiptRequestError

@Immutable
internal sealed interface ReceiptSaveState {
    data object Idle : ReceiptSaveState
    data object Saving : ReceiptSaveState
    data object PhotoFailed : ReceiptSaveState
    data class InvalidInput(@StringRes val messageRes: Int) : ReceiptSaveState
    data class Failed(val error: ReceiptRequestError) : ReceiptSaveState
    data class Conflict(val loadError: ReceiptRequestError? = null) : ReceiptSaveState
    data object LoadingLatest : ReceiptSaveState
    data class ReviewLatest(val receipt: Receipt) : ReceiptSaveState

    val isBusy: Boolean get() = this == Saving || this == LoadingLatest
}
