package com.nordix.chekly.data

import java.io.IOException
import kotlin.time.Duration

sealed interface ReceiptRequestError {
    data object Unauthorized : ReceiptRequestError
    data object NotFound : ReceiptRequestError
    data object Conflict : ReceiptRequestError
    data class RateLimited(val retryAfter: Duration) : ReceiptRequestError
    data object Timeout : ReceiptRequestError
    data object Offline : ReceiptRequestError
    data object Unavailable : ReceiptRequestError
    data object InvalidData : ReceiptRequestError
}

internal class ReceiptRequestException(val error: ReceiptRequestError) : IOException()
