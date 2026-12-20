package com.nordix.chekly.data.network

import com.nordix.chekly.data.model.error.ReceiptRequestError
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal fun HttpResponse.toReceiptRequestError(): ReceiptRequestError = when (status) {
    HttpStatusCode.BadRequest -> ReceiptRequestError.InvalidData
    HttpStatusCode.Unauthorized -> ReceiptRequestError.Unauthorized
    HttpStatusCode.NotFound -> ReceiptRequestError.NotFound
    HttpStatusCode.Conflict -> ReceiptRequestError.Conflict
    HttpStatusCode.TooManyRequests -> ReceiptRequestError.RateLimited(retryAfter(headers[HttpHeaders.RetryAfter]))
    else -> ReceiptRequestError.Unavailable
}

private fun retryAfter(header: String?): Duration {
    val value = header?.trim() ?: return 3.seconds
    value.toLongOrNull()?.let { return it.coerceAtLeast(0).seconds }

    val format = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US)
    format.isLenient = false
    val position = ParsePosition(0)
    val date = format.parse(value, position)
    if (date == null || position.index != value.length) return 3.seconds

    return (date.time - System.currentTimeMillis()).coerceAtLeast(0).milliseconds
}
