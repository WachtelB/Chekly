package com.nordix.chekly

import com.nordix.chekly.data.model.search.HistorySync
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.search.ReceiptPage
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.sampleReceipts
import com.nordix.chekly.data.repository.impl.observeRefreshedPeriods
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReceiptMonthLoaderTest {
    private val receipt = sampleReceipts.first()
    private val month = SelectedPeriod(receipt.monthIndex, receipt.year)

    @Test
    fun cachedReceiptsAppearDuringRefreshAndKeepUpdatingAfterNetworkError() = runTest {
        val networkFinished = CompletableDeferred<Unit>()
        val repository = PeriodsRepository().apply {
            cache.value = mapOf(month to listOf(receipt))
            refresh = {
                networkFinished.await()
                throw ReceiptRequestException(ReceiptRequestError.Offline)
            }
        }
        val emitted = mutableListOf<List<Receipt>?>()
        val observer = launch { repository.observeRefreshedPeriods(listOf(month)).toList(emitted) }

        runCurrent()
        assertEquals(listOf(listOf(receipt)), emitted)
        assertEquals(listOf(month), repository.requests)
        networkFinished.complete(Unit)
        runCurrent()
        assertTrue(observer.isActive)

        val updated = receipt.copy(shopName = "Updated shop")
        repository.cache.value = mapOf(month to listOf(updated))
        runCurrent()
        assertEquals(listOf(listOf(receipt), listOf(updated)), emitted)
        observer.cancelAndJoin()
    }

    @Test
    fun emptyCacheReportsServerError() = runTest {
        val error = ReceiptRequestException(ReceiptRequestError.Unavailable)
        val repository = PeriodsRepository().apply { refresh = { throw error } }
        val failures = mutableListOf<Throwable>()

        val emitted = repository.observeRefreshedPeriods(listOf(month)).catch { failures += it }.toList()

        assertEquals(listOf<List<Receipt>?>(null), emitted)
        assertEquals(listOf(error), failures)
    }

    @Test
    fun emptyOfflineMonthKeepsObservingNewReceipts() = runTest {
        val repository = PeriodsRepository().apply {
            refresh = { throw ReceiptRequestException(ReceiptRequestError.Offline) }
        }
        val emitted = mutableListOf<List<Receipt>?>()
        val observer = launch { repository.observeRefreshedPeriods(listOf(month)).toList(emitted) }
        runCurrent()

        repository.cache.value = mapOf(month to listOf(receipt))
        runCurrent()

        assertEquals(listOf<List<Receipt>?>(null, emptyList(), listOf(receipt)), emitted)
        observer.cancelAndJoin()
    }

    @Test
    fun refreshesYearInParallelAndKeepsSuccessfulMonths() = runTest {
        val periods = (0 until 12).map { SelectedPeriod(it, month.year) }
        var active = 0
        var maxActive = 0
        val repository = PeriodsRepository().apply {
            refresh = { period ->
                active++
                maxActive = maxOf(active, maxActive)
                try {
                    delay(100)
                    if (period == periods.first()) throw ReceiptRequestException(ReceiptRequestError.Offline)
                    val saved = receipt.copy(id = period.monthIndex.toString(), monthIndex = period.monthIndex)
                    cache.value = cache.value + (period to listOf(saved))
                } finally {
                    active--
                }
            }
        }
        val emitted = mutableListOf<List<Receipt>?>()
        val observer = launch { repository.observeRefreshedPeriods(periods).toList(emitted) }

        advanceUntilIdle()

        assertEquals(3, maxActive)
        assertEquals(periods, repository.requests)
        assertEquals(periods.drop(1).map { it.monthIndex }, emitted.last()?.map { it.monthIndex })
        observer.cancelAndJoin()
    }

    @Test
    fun skipsFreshCompleteMonthsAndRefreshesIncompleteMonthsOrOnRetry() = runTest {
        val other = month.copy(monthIndex = (month.monthIndex + 1) % 12)
        val now = 1000L
        val full = HistorySync(ReceiptPage(true, receipt.amountRub, null), syncedAtMillis = now)
        val repository = PeriodsRepository().apply {
            syncs = mapOf(month to full, other to full.copy(page = full.page.copy(nextCursor = "next")))
        }

        val initial = launch { repository.observeRefreshedPeriods(listOf(month, other), now = { now }).collect {} }
        runCurrent()
        initial.cancelAndJoin()
        assertEquals(listOf(other), repository.requests)

        val retry = launch {
            repository.observeRefreshedPeriods(listOf(month), forceRefresh = true, now = { now }).collect {}
        }
        runCurrent()
        retry.cancelAndJoin()
        assertEquals(listOf(other, month), repository.requests)
    }

    @Test
    fun cancellingObserverCancelsActiveRefresh() = runTest {
        val cancelled = CompletableDeferred<Unit>()
        val repository = PeriodsRepository().apply {
            refresh = {
                try {
                    awaitCancellation()
                } finally {
                    cancelled.complete(Unit)
                }
            }
        }
        val observer = launch { repository.observeRefreshedPeriods(listOf(month)).collect {} }
        runCurrent()

        observer.cancelAndJoin()

        assertTrue(cancelled.isCompleted)
    }

    private class PeriodsRepository : FakeReceiptRepository() {
        val cache = MutableStateFlow<Map<SelectedPeriod, List<Receipt>>>(emptyMap())
        val requests = mutableListOf<SelectedPeriod>()
        var syncs: Map<SelectedPeriod, HistorySync> = emptyMap()
        var refresh: suspend (SelectedPeriod) -> Unit = {}

        override fun observeForPeriod(period: SelectedPeriod) = cache.map { it[period].orEmpty() }

        override suspend fun readSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder) =
            syncs[period]

        override suspend fun refreshPeriod(period: SelectedPeriod) {
            requests += period
            refresh(period)
        }
    }
}
