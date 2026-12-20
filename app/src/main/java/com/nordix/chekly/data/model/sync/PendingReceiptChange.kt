package com.nordix.chekly.data.model.sync

import com.nordix.chekly.data.model.Receipt

internal data class PendingReceiptChange(
    val id: Long,
    val receipt: Receipt,
    val isCreation: Boolean
)
