package com.nordix.chekly.data.model

internal data class PendingReceiptChange(
    val id: Long,
    val receipt: Receipt,
    val isCreation: Boolean
)
