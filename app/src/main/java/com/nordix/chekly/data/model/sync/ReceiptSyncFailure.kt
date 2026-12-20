package com.nordix.chekly.data.model.sync

internal enum class ReceiptSyncFailure {
    Offline,
    Timeout,
    Unauthorized,
    NotFound,
    Conflict,
    InvalidData,
    RateLimited,
    Unavailable,
    BudgetUnavailable
}
