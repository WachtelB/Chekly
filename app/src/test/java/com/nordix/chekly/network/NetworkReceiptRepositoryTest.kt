package com.nordix.chekly.network

import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.network.KtorReceiptRemoteDataSource
import com.nordix.chekly.data.network.createHistoryHttpClient
import com.nordix.chekly.data.repository.impl.loadMonthReceipts
import io.ktor.client.request.get
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkReceiptRepositoryTest {
    @Test
    fun monthOverviewCollectsAllPagesAndRejectsRepeatingCursor() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val first = secondPage.replace("\"id\":\"2\"", "\"id\":\"1\"")
                .replace("\"next_cursor\":null", "\"next_cursor\":\"2\"")
            server.enqueue(jsonResponse(first))
            server.enqueue(jsonResponse(secondPage))
            server.enqueue(jsonResponse(first))
            server.enqueue(jsonResponse(first))
            createHistoryHttpClient(server.url("/api/").toString()).use { client ->
                val api = KtorReceiptRemoteDataSource({ client })
                assertEquals(listOf("1", "2"), api.loadMonthReceipts(SelectedPeriod()).map { it.id })
                val error = runCatching { api.loadMonthReceipts(SelectedPeriod()) }.exceptionOrNull()
                assertEquals(ReceiptRequestError.InvalidData, (error as? ReceiptRequestException)?.error)
                assertEquals(4, server.requestCount)
            }
        }
    }

    @Test
    fun searchReceipts_sendsSearchParametersAndMapsFirstPage() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(
                        """
                        {
                          "items": [{
                            "id": "1",
                            "shop_name": "Пятёрочка",
                            "shop_address": "Москва",
                            "category": "Продукты",
                            "date_text": "25 окт. 2026, 18:40",
                            "month_index": 9,
                            "year": 2026,
                            "items": [{"id": "1_1", "name": "Молоко", "quantity": 2, "price_rub": 95}]
                          }],
                          "has_any_in_period": true,
                          "total_spent_rub": 2500,
                          "next_cursor": "2"
                        }
                        """.trimIndent()
                    )
                    .build()
            )

            createHistoryHttpClient(server.url("/api/").toString(), tokenProvider = { "test-token" }).use { client ->
                val log = mutableListOf<String>()
                val repository = KtorReceiptRemoteDataSource({ client }, logRequest = { log.add(it) })
                val page = repository.searchReceipts(
                    period = SelectedPeriod(monthIndex = 9, year = 2026),
                    query = "молоко",
                    category = "Продукты",
                    sortOrder = ReceiptSortOrder.BY_AMOUNT_ASC
                )

                val request = checkNotNull(server.takeRequest(1, TimeUnit.SECONDS))
                assertEquals("GET", request.method)
                assertEquals("/api/receipts", request.url.encodedPath)
                assertEquals("10", request.url.queryParameter("month"))
                assertEquals("2026", request.url.queryParameter("year"))
                assertEquals("молоко", request.url.queryParameter("q"))
                assertEquals("Продукты", request.url.queryParameter("category"))
                assertEquals("amount_asc", request.url.queryParameter("sort"))
                assertEquals("2", request.url.queryParameter("limit"))
                assertNull(request.url.queryParameter("cursor"))
                assertEquals("application/json", request.headers["Accept"])
                assertEquals("Bearer test-token", request.headers["Authorization"])

                val receipt = page.receipts.single()
                assertEquals("1", receipt.id)
                assertEquals("Пятёрочка", receipt.shopName)
                assertEquals("Молоко", receipt.items.single().name)
                assertEquals(190L, receipt.amountRub)
                assertTrue(page.hasAnyInPeriod)
                assertEquals(2500L, page.totalSpentRub)
                assertEquals("2", page.nextCursor)

                server.enqueue(MockResponse.Builder().code(500).build())
                assertEquals(ReceiptRequestError.Unavailable, requestError(repository, cursor = page.nextCursor))
                val failedRequest = checkNotNull(server.takeRequest(1, TimeUnit.SECONDS))
                assertEquals("2", failedRequest.url.queryParameter("cursor"))
                assertEquals(2, server.requestCount)

                server.enqueue(jsonResponse(secondPage))
                val next = search(repository, cursor = page.nextCursor)
                val nextRequest = checkNotNull(server.takeRequest(1, TimeUnit.SECONDS))
                assertEquals("2", nextRequest.url.queryParameter("cursor"))
                assertEquals("2", next.receipts.single().id)
                assertNull(next.nextCursor)
                assertEquals(listOf(200, 500, 200).map { "GET /api/receipts → HTTP $it" }, log)
            }
        }
    }

    @Test
    fun httpErrors_keepStatusMeaningWithUnreadableBody() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            createHistoryHttpClient(server.url("/api/").toString()).use { client ->
                val log = mutableListOf<String>()
                val repository = KtorReceiptRemoteDataSource({ client }, logRequest = { log.add(it) })
                val cases = mapOf(
                    401 to ReceiptRequestError.Unauthorized,
                    404 to ReceiptRequestError.NotFound,
                    409 to ReceiptRequestError.Conflict,
                    429 to ReceiptRequestError.RateLimited(5.seconds),
                    500 to ReceiptRequestError.Unavailable,
                    418 to ReceiptRequestError.Unavailable
                )
                for ((code, expected) in cases) {
                    server.enqueue(
                        MockResponse.Builder().code(code).addHeader("Retry-After", "5").body("<html>error</html>").build()
                    )
                    assertEquals(expected, requestError(repository))
                }
                server.enqueue(MockResponse.Builder().code(429).build())
                assertEquals(ReceiptRequestError.RateLimited(3.seconds), requestError(repository))
                assertEquals((cases.keys.toList() + 429).map { "GET /api/receipts → HTTP $it" }, log)
            }
        }
    }

    @Test
    fun invalidResponseAndTimeout_allowManualRetry() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            createHistoryHttpClient(server.url("/api/").toString(), requestTimeoutMillis = 500).use { client ->
                val log = mutableListOf<String>()
                val repository = KtorReceiptRemoteDataSource({ client }, logRequest = { log.add(it) })
                server.enqueue(jsonResponse("{"))
                assertEquals(ReceiptRequestError.InvalidData, requestError(repository))

                server.enqueue(MockResponse.Builder().headersDelay(2, TimeUnit.SECONDS).build())
                assertEquals(ReceiptRequestError.Timeout, requestError(repository))

                server.enqueue(jsonResponse(emptyPage))
                assertTrue(search(repository).receipts.isEmpty())
                assertEquals(3, server.requestCount)
                assertTrue("GET /api/receipts → INVALID_DATA" in log)
                assertTrue("GET /api/receipts → TIMEOUT" in log)
            }
        }
    }

    @Test
    fun authorization_isOnlySentToApiOrigin() = runBlocking {
        MockWebServer().use { api ->
            MockWebServer().use { other ->
                api.start()
                other.start()
                other.enqueue(MockResponse.Builder().build())
                createHistoryHttpClient(api.url("/api/").toString(), tokenProvider = { "test-token" }).use { client ->
                    client.get(other.url("/receipts").toString())
                    val request = checkNotNull(other.takeRequest(1, TimeUnit.SECONDS))
                    assertNull(request.headers["Authorization"])
                }
            }
        }
    }

    @Test
    fun cancellationOfSentRequest_isNotReportedAsNetworkError() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            createHistoryHttpClient(server.url("/api/").toString()).use { client ->
                val log = mutableListOf<String>()
                val repository = KtorReceiptRemoteDataSource({ client }, logRequest = { log.add(it) })
                val outcome = CompletableDeferred<Exception>()
                val pending = launch {
                    try {
                        search(repository, cursor = "2")
                    } catch (failure: Exception) {
                        outcome.complete(failure)
                        throw failure
                    }
                }

                val sent = withContext(Dispatchers.IO) { server.takeRequest(3, TimeUnit.SECONDS) }
                assertEquals("2", checkNotNull(sent).url.queryParameter("cursor"))
                withTimeout(3.seconds) { pending.cancelAndJoin() }
                assertTrue(withTimeout(3.seconds) { outcome.await() } is CancellationException)
                assertTrue(log.isEmpty())

                server.enqueue(jsonResponse(emptyPage))
                val next = withTimeout(3.seconds) { search(repository) }
                assertTrue(next.receipts.isEmpty())
                assertEquals(2, server.requestCount)
                assertEquals(listOf("GET /api/receipts → HTTP 200"), log)
            }
        }
    }

    private suspend fun search(repository: KtorReceiptRemoteDataSource, cursor: String? = null) =
        repository.searchReceipts(SelectedPeriod(), "", null, ReceiptSortOrder.BY_DATE_DESC, cursor)

    private suspend fun requestError(repository: KtorReceiptRemoteDataSource, cursor: String? = null): ReceiptRequestError = try {
        search(repository, cursor)
        error("Expected failed request")
    } catch (error: ReceiptRequestException) {
        error.error
    }

    private fun jsonResponse(body: String) = MockResponse.Builder()
        .addHeader("Content-Type", "application/json")
        .body(body)
        .build()

    private val emptyPage = """{"items":[],"has_any_in_period":false,"total_spent_rub":0}"""
    private val secondPage = """
        {
          "items":[{
            "id":"2","shop_name":"Яндекс Заправки","shop_address":"Москва",
            "category":"Транспорт","date_text":"24 окт. 2026","month_index":9,"year":2026,
            "items":[{"id":"2_1","name":"АИ-95","quantity":1,"price_rub":60}]
          }],
          "has_any_in_period":true,"total_spent_rub":2500,"next_cursor":null
        }
    """.trimIndent()
}
