package com.nordix.chekly

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.data.BudgetLimitsDataSource
import com.nordix.chekly.data.HistorySync
import com.nordix.chekly.data.MonthlyBudgetLimits
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptHistorySource
import com.nordix.chekly.data.ReceiptPage
import com.nordix.chekly.data.ReceiptRequestError
import com.nordix.chekly.data.ReceiptRequestException
import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.SelectedPeriod
import com.nordix.chekly.data.sampleReceipts
import com.nordix.chekly.history.HistoryListResult
import com.nordix.chekly.history.HistoryViewModel
import com.nordix.chekly.history.historyCacheLifetimeMillis
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistorySyncTest {
    @Test
    fun freshHistoryUsesRoomAndRefreshesWhenItExpires() = testHistory(withCache = true) { viewModel, source ->
        advance(300)
        assertEquals(0, source.requests)
        assertEquals(source.sync?.syncedAtMillis, viewModel.uiState.value.lastSyncedAtMillis)

        advance(historyCacheLifetimeMillis - 301)
        assertEquals(0, source.requests)
        advance(1)
        assertEquals(1, source.requests)
        assertEquals(source.sync?.syncedAtMillis, viewModel.uiState.value.lastSyncedAtMillis)
        assertNull(viewModel.uiState.value.savedReceipts)
    }

    @Test
    fun manualRefreshKeepsReceiptsAndLastSuccessWhenServerFails() = testHistory(withCache = true) { viewModel, source ->
        advance(300)
        val before = source.sync
        source.failure = ReceiptRequestError.Unavailable

        viewModel.onRetry()
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(1, source.requests)
        assertEquals(source.local.value, (state.result as HistoryListResult.Content).receipts)
        assertTrue(state.savedReceipts?.stale == true)
        assertEquals(ReceiptRequestError.Unavailable, state.savedReceipts?.error)
        assertEquals(before?.syncedAtMillis, state.lastSyncedAtMillis)
        assertEquals(before, source.sync)
    }

    @Test
    fun firstLoadOfflineCanBeRetried() = testHistory(withCache = false) { viewModel, source ->
        source.failure = ReceiptRequestError.Offline
        advance(300)
        assertEquals(HistoryListResult.Offline, viewModel.uiState.value.result)

        source.failure = null
        viewModel.onRetry()
        runCurrent()
        assertEquals(2, source.requests)
        assertTrue(viewModel.uiState.value.result is HistoryListResult.Content)
    }

    @Test
    fun losingConnectionMarksEvenFreshReceiptsAsSaved() = testHistory(withCache = true) { viewModel, source ->
        advance(300)
        source.online.value = false
        runCurrent()

        assertEquals(0, source.requests)
        assertTrue(viewModel.uiState.value.savedReceipts?.stale == true)
        assertTrue(viewModel.uiState.value.result is HistoryListResult.Content)
    }

    private fun testHistory(
        withCache: Boolean,
        test: suspend TestScope.(HistoryViewModel, SyncSource) -> Unit
    ) = runTest {
        val now = { 1_000_000L + testScheduler.currentTime }
        val source = SyncSource(now, withCache)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val budget = object : BudgetLimitsDataSource {
            override suspend fun loadMonthlyLimits(
                monthIndex: Int,
                year: Int,
                simulateError: Boolean,
                ioDispatcher: CoroutineDispatcher
            ) = MonthlyBudgetLimits(10_000, emptyMap())
        }
        Dispatchers.setMain(dispatcher)
        val viewModel = HistoryViewModel(SavedStateHandle(), source, budget, now = now, networkAvailable = source.online)
        val collector = backgroundScope.launch { viewModel.uiState.collect {} }
        try {
            runCurrent()
            test(viewModel, source)
        } finally {
            collector.cancel()
            viewModel.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private fun TestScope.advance(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    private class SyncSource(private val now: () -> Long, withCache: Boolean) : ReceiptHistorySource {
        private val receipt = sampleReceipts.first()
        private val page = ReceiptPage(true, receipt.amountRub, null)
        val local = MutableStateFlow<List<Receipt>>(if (withCache) listOf(receipt) else emptyList())
        val online = MutableStateFlow(true)
        var sync = if (withCache) HistorySync(page, now()) else null
            private set
        var requests = 0
            private set
        var failure: ReceiptRequestError? = null

        override fun observeForPeriod(period: SelectedPeriod) = local

        override suspend fun readSync(period: SelectedPeriod, category: String?, sortOrder: ReceiptSortOrder) = sync

        override suspend fun refreshPage(
            period: SelectedPeriod,
            query: String,
            category: String?,
            sortOrder: ReceiptSortOrder,
            cursor: String?
        ): ReceiptPage {
            requests++
            failure?.let { throw ReceiptRequestException(it) }
            local.value = listOf(receipt)
            sync = HistorySync(page, now())
            return page
        }
    }
}
