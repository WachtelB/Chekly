package com.nordix.chekly.data.model.search

import kotlin.time.Duration.Companion.minutes

data class HistorySync(val page: ReceiptPage, val syncedAtMillis: Long, val invalidated: Boolean = false)

internal val historyCacheLifetimeMillis = 5.minutes.inWholeMilliseconds

internal fun HistorySync?.freshForMillis(now: Long): Long {
    val syncedAt = this?.syncedAtMillis ?: return 0L
    if (invalidated || syncedAt > now) return 0L
    return (historyCacheLifetimeMillis - (now - syncedAt)).coerceAtLeast(0L)
}
