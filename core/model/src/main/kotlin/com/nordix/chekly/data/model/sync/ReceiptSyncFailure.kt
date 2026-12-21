package com.nordix.chekly.data.model.sync

enum class ReceiptSyncFailure {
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
