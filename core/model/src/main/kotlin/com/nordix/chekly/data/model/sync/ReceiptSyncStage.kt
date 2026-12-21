package com.nordix.chekly.data.model.sync

enum class ReceiptSyncStage {
    Queued,
    Uploading,
    Downloading,
    CheckingBudget,
    Retrying,
    Succeeded,
    Failed,
    Cancelled
}
