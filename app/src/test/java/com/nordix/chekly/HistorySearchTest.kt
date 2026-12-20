package com.nordix.chekly

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.data.BudgetLimitsDataSource
import com.nordix.chekly.data.BudgetLimitsRepository
import com.nordix.chekly.data.MonthlyBudgetLimits
import com.nordix.chekly.data.ReceiptCategory
import com.nordix.chekly.data.ReceiptSearchResponse
import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.ReceiptsDataSource
import com.nordix.chekly.data.SelectedPeriod
import com.nordix.chekly.data.sampleReceipts
import com.nordix.chekly.history.HistoryListResult
import com.nordix.chekly.history.HistoryViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
class HistorySearchTest {

    @Test
    fun debounce_waitsForPauseAndSearchesOnlyForLatestQuery() = testHistory { history ->
        history.viewModel.onQueryChange("п")
        advance(100)
        history.viewModel.onQueryChange("пя")
        advance(100)
        history.viewModel.onQueryChange("пят")

        advance(299)
        assertEquals("пят", history.viewModel.uiState.value.query)
        assertTrue(history.receipts.startedQueries.isEmpty())

        advance(1)
        assertEquals(listOf("пят"), history.receipts.startedQueries)
    }

    @Test
    fun distinctUntilChanged_ignoresTrailingSpaceInQuery() = testHistory { history ->
        history.viewModel.onQueryChange("кафе")
        advance(850)
        assertEquals(listOf("кафе"), history.receipts.startedQueries)

        history.viewModel.onQueryChange("кафе ")
        advance(300)

        assertEquals("кафе ", history.viewModel.uiState.value.query)
        assertEquals(listOf("кафе"), history.receipts.startedQueries)
    }

    @Test
    fun flatMapLatest_cancelsRunningSearchAndPublishesOnlyLatestResult() = testHistory { history ->
        history.receipts.responseDelayMillis = 1_000
        history.viewModel.onQueryChange("старый")
        advance(300)
        assertEquals(listOf("старый"), history.receipts.startedQueries)

        history.viewModel.onQueryChange("новый")
        advance(300)
        assertEquals(listOf("старый", "новый"), history.receipts.startedQueries)
        assertEquals(listOf("старый"), history.receipts.cancelledQueries)

        advance(1_000)
        val publishedContent = history.results.filterIsInstance<HistoryListResult.Content>()
        assertEquals(listOf("новый"), publishedContent.map { it.receipts.single().shopName })
        assertTrue(history.results.none { it is HistoryListResult.Error })
    }

    @Test
    fun parallelLoading_finishesAt550MillisAndKeepsReceiptsWhenLimitsFail() = testHistory { history ->
        advance(300)
        assertEquals(listOf(""), history.receipts.startedQueries)

        advance(549)
        assertEquals(HistoryListResult.Loading, history.viewModel.uiState.value.result)

        advance(1)
        val loaded = history.viewModel.uiState.value.result as HistoryListResult.Content
        assertEquals(27_000L, loaded.limits?.totalLimitRub)
        assertEquals(15_000L, loaded.limits?.byCategory?.get(ReceiptCategory.GROCERIES))
        assertNull(loaded.limitsErrorRes)

        history.viewModel.onQueryChange("limit_error")
        advance(300)
        assertEquals(listOf("", ""), history.receipts.startedQueries)
        assertEquals(HistoryListResult.Loading, history.viewModel.uiState.value.result)

        advance(550)
        val partial = history.viewModel.uiState.value.result as HistoryListResult.Content
        assertEquals(loaded.receipts, partial.receipts)
        assertTrue(partial.receipts.isNotEmpty())
        assertNull(partial.limits)
        assertEquals(R.string.history_limits_error, partial.limitsErrorRes)
    }

    private fun testHistory(test: suspend TestScope.(HistoryFixture) -> Unit) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val history = HistoryFixture(dispatcher)
        val collector = backgroundScope.launch {
            history.viewModel.uiState.collect { history.results.add(it.result) }
        }

        try {
            runCurrent()
            test(history)
        } finally {
            collector.cancel()
            history.viewModel.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private fun TestScope.advance(milliseconds: Long) {
        advanceTimeBy(milliseconds)
        runCurrent()
    }
}

private class HistoryFixture(testDispatcher: CoroutineDispatcher) {
    val receipts = TestReceiptsDataSource()
    val results = mutableListOf<HistoryListResult>()

    private val budget = object : BudgetLimitsDataSource {
        override suspend fun loadMonthlyLimits(
            monthIndex: Int,
            year: Int,
            simulateError: Boolean,
            ioDispatcher: CoroutineDispatcher
        ): MonthlyBudgetLimits = BudgetLimitsRepository.loadMonthlyLimits(
            monthIndex = monthIndex,
            year = year,
            simulateError = simulateError,
            ioDispatcher = testDispatcher
        )
    }

    val viewModel = HistoryViewModel(SavedStateHandle(), receipts, budget)
}

private class TestReceiptsDataSource : ReceiptsDataSource {
    val startedQueries = mutableListOf<String>()
    val cancelledQueries = mutableListOf<String>()
    var responseDelayMillis = 350L

    override suspend fun searchReceipts(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder
    ): ReceiptSearchResponse {
        startedQueries.add(query)
        try {
            delay(responseDelayMillis)
        } catch (error: CancellationException) {
            cancelledQueries.add(query)
            throw error
        }

        val original = sampleReceipts.first()
        val receipt = original.copy(shopName = query.ifEmpty { original.shopName })
        return ReceiptSearchResponse(
            receipts = listOf(receipt),
            hasAnyInPeriod = true,
            totalSpentRub = receipt.amountRub
        )
    }
}
