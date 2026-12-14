package com.nordix.chekly.history.list

import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.search.freshForMillis
import com.nordix.chekly.data.model.search.historyCacheLifetimeMillis
import com.nordix.chekly.data.repository.ReceiptRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

internal fun ReceiptRepository.offlineHistory(params: HistorySearchParams) = flow {
    val lastSync = readSync(params.period, params.category, params.sortOrder)
    emit(HistoryRefreshState.Failed(ReceiptRequestError.Offline, lastSync))
}

internal fun ReceiptRepository.automaticHistoryRefreshes(params: HistorySearchParams, now: () -> Long) = flow {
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
