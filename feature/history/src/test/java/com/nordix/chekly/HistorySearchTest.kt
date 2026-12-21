package com.nordix.chekly

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.search.ReceiptPage
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.search.ReceiptSearchResponse
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.sampleReceipts
import com.nordix.chekly.data.model.search.toReceiptPage
import com.nordix.chekly.history.list.HistoryListResult
import com.nordix.chekly.history.list.HistoryNextPage
import com.nordix.chekly.history.domain.LoadHistoryPage
import com.nordix.chekly.history.list.HistoryViewModel
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistorySearchTest {

    @Test
    fun changingTheInjectedPeriodUpdatesHistory() = testHistory { history ->
        advance(850)
        history.periods.setPeriod(10, 2026)
        advance(850)
        assertEquals(10, history.viewModel.uiState.value.selectedMonthIndex)
        assertEquals(2026, history.viewModel.uiState.value.selectedYear)
    }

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
        assertEquals(listOf("новый"), publishedContent.map { it.receipts.single().shopName }.distinct())
        assertTrue(history.results.none { it is HistoryListResult.Error })
    }

    @Test
    fun parallelLoading_finishesAt550MillisAndKeepsReceiptsWhenLimitsFail() = testHistory { history ->
        advance(300)
        assertEquals(listOf(""), history.receipts.startedQueries)

        advance(349)
        assertEquals(HistoryListResult.Loading, history.viewModel.uiState.value.result)

        advance(1)
        assertNull(history.content.limits)
        advance(200)
        val loaded = history.viewModel.uiState.value.result as HistoryListResult.Content
        assertEquals(27_000L, loaded.limits?.totalLimitRub)
        assertFalse(loaded.limitsLoadFailed)

        history.viewModel.onQueryChange("limit_error")
        advance(300)
        assertEquals(listOf("", ""), history.receipts.startedQueries)
        assertEquals(loaded.receipts, history.content.receipts)

        advance(550)
        val partial = history.viewModel.uiState.value.result as HistoryListResult.Content
        assertEquals(loaded.receipts, partial.receipts)
        assertTrue(partial.receipts.isNotEmpty())
        assertNull(partial.limits)
        assertTrue(partial.limitsLoadFailed)
    }

    @Test
    fun localReceiptChangesUpdateHistoryWithoutAnotherRequest() = testHistory { history ->
        advance(850)
        val original = history.content.receipts.single()
        val edited = original.copy(shopName = "Мой магазин", version = original.version + 1)
        history.receipts.local.value = listOf(edited)
        runCurrent()

        assertEquals(listOf(edited), history.content.receipts)
        assertEquals(listOf<String?>(null), history.receipts.startedCursors)
    }

    @Test
    fun nextPageFailure_keepsReceiptsAndRetryReusesCursorWithoutDuplicates() = testHistory { history ->
        history.receipts.firstCursor = "2"
        var failPage = true
        history.receipts.loadPage = {
            if (failPage) throw ReceiptRequestException(ReceiptRequestError.Unavailable)
            ReceiptSearchResponse(sampleReceipts.take(2), hasAnyInPeriod = true, totalSpentRub = 9_000)
        }
        advance(850)
        val first = history.content

        history.viewModel.onLoadMore()
        runCurrent()
        assertEquals(HistoryNextPage.Loading, history.content.nextPage)
        advance(350)
        assertEquals(first.receipts, history.content.receipts)
        assertEquals(HistoryNextPage.Error(ReceiptRequestError.Unavailable), history.content.nextPage)

        failPage = false
        history.viewModel.onLoadMore()
        advance(350)
        assertEquals(listOf(null, "2", "2"), history.receipts.startedCursors)
        assertEquals(listOf("1", "2"), history.content.receipts.map { it.id })
        assertEquals(first.totalSpentRub, history.content.totalSpentRub)
        assertNull(history.content.nextCursor)
    }

    @Test
    fun newQuery_cancelsNextPageOfPreviousSearch() = testHistory { history ->
        history.receipts.firstCursor = "2"
        advance(850)
        history.viewModel.onLoadMore()
        runCurrent()
        history.viewModel.onQueryChange("другой")
        advance(300)
        assertEquals(listOf("2"), history.receipts.cancelledCursors)
        assertEquals(listOf(null, "2", null), history.receipts.startedCursors)
        advance(550)
        assertEquals("другой", history.content.receipts.single().shopName)
    }

    @Test
    fun rateLimit_unlocksRetryAndKeepsNextPageCursor() = testHistory { history ->
        history.receipts.firstCursor = "2"
        history.receipts.loadPage = { throw ReceiptRequestException(ReceiptRequestError.RateLimited(2.seconds)) }
        advance(850)
        history.viewModel.onLoadMore()
        advance(350)
        assertTrue(history.viewModel.uiState.value.retryBlocked)
        assertEquals("2", history.content.nextCursor)

        history.viewModel.onLoadMore()
        advance(1_999)
        assertEquals(listOf(null, "2"), history.receipts.startedCursors)
        advance(1)
        assertTrue(!history.viewModel.uiState.value.retryBlocked)
        history.viewModel.onLoadMore()
        runCurrent()
        assertEquals(listOf(null, "2", "2"), history.receipts.startedCursors)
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

private class HistoryFixture(dispatcher: CoroutineDispatcher) {
    val receipts = TestReceiptsDataSource()
    val results = mutableListOf<HistoryListResult>()
    val content: HistoryListResult.Content get() = viewModel.uiState.value.result as HistoryListResult.Content

    val periods = FakePeriodRepository()
    private val limits = FakeBudgetLimitsRepository(delayMillis = 550)
    val viewModel = HistoryViewModel(
        SavedStateHandle(), receipts, periods, limits, FakeHistorySettingsRepository(),
        loadHistoryPage = LoadHistoryPage(receipts, limits),
        defaultDispatcher = dispatcher
    )
}

private class TestReceiptsDataSource : FakeReceiptRepository() {
    val local = MutableStateFlow<List<Receipt>>(emptyList())
    val startedQueries = mutableListOf<String>()
    val cancelledQueries = mutableListOf<String>()
    val startedCursors = mutableListOf<String?>()
    val cancelledCursors = mutableListOf<String?>()
    var responseDelayMillis = 350L
    var firstCursor: String? = null
    var loadPage: (String) -> ReceiptSearchResponse = {
        ReceiptSearchResponse(emptyList(), hasAnyInPeriod = true, totalSpentRub = 0L)
    }

    override fun observeForPeriod(period: SelectedPeriod) = local

    override suspend fun refreshPage(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        cursor: String?
    ): ReceiptPage {
        startedQueries.add(query)
        startedCursors.add(cursor)
        try {
            delay(responseDelayMillis)
        } catch (error: CancellationException) {
            cancelledQueries.add(query)
            cancelledCursors.add(cursor)
            throw error
        }
        val page = if (cursor == null) firstPage(query) else loadPage(cursor)
        val updatedIds = page.receipts.map { it.id }.toSet()
        local.value = local.value.filterNot { it.id in updatedIds } + page.receipts
        return page.toReceiptPage()
    }

    private fun firstPage(query: String): ReceiptSearchResponse {
        val original = sampleReceipts.first()
        val receipt = original.copy(shopName = query.ifEmpty { original.shopName })
        return ReceiptSearchResponse(
            receipts = listOf(receipt),
            hasAnyInPeriod = true,
            totalSpentRub = receipt.amountRub,
            nextCursor = firstCursor
        )
    }
}
