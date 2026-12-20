package com.nordix.chekly.data

import kotlin.time.Duration

sealed interface ReceiptRequestError {
    data object Unauthorized : ReceiptRequestError
    data object NotFound : ReceiptRequestError
    data object Conflict : ReceiptRequestError
    data class RateLimited(val retryAfter: Duration) : ReceiptRequestError
    data object Timeout : ReceiptRequestError
    data object Unavailable : ReceiptRequestError
    data object InvalidData : ReceiptRequestError
}
