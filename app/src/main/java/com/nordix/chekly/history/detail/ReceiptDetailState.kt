package com.nordix.chekly.history.detail

import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.sync.ReceiptSyncStatus

internal sealed interface ReceiptDetailState {
    data object Loading : ReceiptDetailState
    data class Content(
        val receipt: Receipt,
        val stale: Boolean = false,
        val photoUri: String? = null,
        val photoRevision: Long = 0L,
        val syncStatus: ReceiptSyncStatus = ReceiptSyncStatus.Synced
    ) : ReceiptDetailState
    data class Error(val error: ReceiptRequestError) : ReceiptDetailState
}

internal enum class ReceiptDeleteState {
    Idle,
    Deleting,
    Deleted,
    Failed
}
