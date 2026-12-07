package com.nordix.chekly.history

import com.nordix.chekly.data.HistorySync
import com.nordix.chekly.data.ReceiptHistorySource
import com.nordix.chekly.data.ReceiptRequestError
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlin.time.Duration.Companion.minutes

internal val historyCacheLifetimeMillis = 5.minutes.inWholeMilliseconds

internal fun ReceiptHistorySource.offlineHistory(params: HistorySearchParams) = flow {
    val lastSync = readSync(params.period, params.category, params.sortOrder)
    emit(HistoryRefreshState.Failed(ReceiptRequestError.Offline, lastSync))
}

internal fun HistorySync?.freshForMillis(now: Long): Long {
    val syncedAt = this?.syncedAtMillis ?: return 0L
    if (invalidated || syncedAt > now) return 0L
    return (historyCacheLifetimeMillis - (now - syncedAt)).coerceAtLeast(0L)
}

internal fun ReceiptHistorySource.automaticHistoryRefreshes(params: HistorySearchParams, now: () -> Long) = flow {
    suspend fun remaining() = if (params.canUseCachedPage) {
        readSync(params.period, params.category, params.sortOrder).freshForMillis(now())
    } else 0L

    emit(false)
    while (true) {
        val timeLeft = remaining()
        delay(if (timeLeft > 0L) timeLeft else historyCacheLifetimeMillis)
        if (remaining() == 0L) emit(false)
    }
}
