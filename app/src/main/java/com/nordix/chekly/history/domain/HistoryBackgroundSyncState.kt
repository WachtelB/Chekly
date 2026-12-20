package com.nordix.chekly.history.domain

import com.nordix.chekly.data.model.sync.ReceiptBudgetCheck
import com.nordix.chekly.data.model.sync.ReceiptSyncFailure
import com.nordix.chekly.data.model.sync.ReceiptSyncStage

internal data class HistoryBackgroundSyncState(
    val stage: ReceiptSyncStage,
    val failure: ReceiptSyncFailure?,
    val budget: ReceiptBudgetCheck?
)
