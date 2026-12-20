package com.nordix.chekly.ui.receipt

import androidx.annotation.StringRes
import com.nordix.chekly.core.R
import com.nordix.chekly.data.model.error.ReceiptRequestError

@StringRes
fun ReceiptRequestError.messageResource(): Int = when (this) {
    ReceiptRequestError.Unauthorized -> R.string.history_error_auth
    ReceiptRequestError.NotFound -> R.string.history_error_not_found
    ReceiptRequestError.Conflict -> R.string.history_error_conflict
    is ReceiptRequestError.RateLimited -> R.string.history_error_rate_limit
    ReceiptRequestError.Timeout -> R.string.history_error_timeout
    ReceiptRequestError.Offline -> R.string.history_error_offline
    ReceiptRequestError.Unavailable -> R.string.history_error_connection
    ReceiptRequestError.InvalidData -> R.string.history_error_invalid_data
}
