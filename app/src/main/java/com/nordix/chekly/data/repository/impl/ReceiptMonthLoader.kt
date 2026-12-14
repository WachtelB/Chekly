package com.nordix.chekly.data.repository.impl

import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.search.freshForMillis
import com.nordix.chekly.data.repository.ReceiptRepository
import com.nordix.chekly.data.repository.datasource.ReceiptRemoteDataSource
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private const val MAX_PARALLEL_PERIODS = 3

internal suspend fun ReceiptRemoteDataSource.loadMonthReceipts(period: SelectedPeriod): List<Receipt> {
    val receipts = linkedMapOf<String, Receipt>()
    val seenCursors = mutableSetOf<String>()
    var cursor: String? = null
    do {
        val page = searchReceipts(period, "", null, ReceiptSortOrder.BY_DATE_DESC, cursor)
        page.receipts.forEach { receipt -> receipts.putIfAbsent(receipt.id, receipt) }
        cursor = page.nextCursor
        if (cursor != null && !seenCursors.add(cursor)) {
            throw ReceiptRequestException(ReceiptRequestError.InvalidData)
        }
    } while (cursor != null)

    return receipts.values.toList()
}

internal fun ReceiptRepository.observeRefreshedPeriods(
    periods: List<SelectedPeriod>,
    forceRefresh: Boolean = false,
    now: () -> Long = System::currentTimeMillis
): Flow<List<Receipt>?> {
    val uniquePeriods = periods.distinct()
    if (uniquePeriods.isEmpty()) return flowOf(emptyList())
    val snapshots = combine(uniquePeriods.map(::observeForPeriod)) { months -> months.flatMap { it } }
    return channelFlow {
        val initialCacheRead = CompletableDeferred<Unit>()
        val cache = launch {
            snapshots.collect { receipts ->
                send(receipts.takeIf { it.isNotEmpty() })
                initialCacheRead.complete(Unit)
            }
        }

        initialCacheRead.await()
        val refreshError = refreshPeriods(uniquePeriods, forceRefresh, now).takeUnless { failure ->
            (failure as? ReceiptRequestException)?.error == ReceiptRequestError.Offline
        }
        cache.cancelAndJoin()

        snapshots.collect { receipts ->
            if (receipts.isEmpty() && refreshError != null) throw refreshError
            send(receipts)
        }
    }.distinctUntilChanged()
}

private suspend fun ReceiptRepository.refreshPeriods(
    periods: List<SelectedPeriod>,
    forceRefresh: Boolean,
    now: () -> Long
): IOException? = coroutineScope {
    val permits = Semaphore(MAX_PARALLEL_PERIODS)
    periods.map { period ->
        async {
            permits.withPermit {
                try {
                    val sync = if (forceRefresh) null else readSync(period, null, ReceiptSortOrder.BY_DATE_DESC)
                    if (sync?.page?.nextCursor != null || sync.freshForMillis(now()) == 0L) {
                        refreshPeriod(period)
                    }
                    null
                } catch (error: IOException) {
                    error
                }
            }
        }
    }.awaitAll().filterNotNull().firstOrNull()
}
