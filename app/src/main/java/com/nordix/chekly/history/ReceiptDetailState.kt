package com.nordix.chekly.history

import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptRequestError

internal sealed interface ReceiptDetailState {
    data object Loading : ReceiptDetailState
    data class Content(val receipt: Receipt) : ReceiptDetailState
    data class Error(val error: ReceiptRequestError) : ReceiptDetailState
}
