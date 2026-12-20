package com.nordix.chekly.network

import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptItem
import com.nordix.chekly.data.ReceiptRequestError
import com.nordix.chekly.data.ReceiptRequestException
import com.nordix.chekly.data.network.dto.CreateReceiptDto
import com.nordix.chekly.data.network.ReceiptApi
import com.nordix.chekly.data.network.dto.UpdateReceiptDto
import com.nordix.chekly.data.network.createHistoryHttpClient
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.concurrent.TimeUnit

class ReceiptDetailsRepositoryTest {
    @Test
    fun createsReceiptWithStableIdAndKeepsPhotosOutOfRequests() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().code(503).build())
            server.enqueue(receiptResponse("Магазин", 1))
            val updates = mutableListOf<Receipt>()
            createHistoryHttpClient(server.url("/api/").toString(), tokenProvider = { "test-token" }).use { client ->
                val repository = ReceiptApi(client, onReceiptSaved = updates::add)
                val receipt = Receipt(
                    id = "demo/1",
                    shopName = "Магазин",
                    shopAddress = "Москва",
                    category = "Продукты",
                    dateText = "25 окт. 2026",
                    items = listOf(ReceiptItem("item", "Молоко", 1, 95)),
                    purchasedAt = "2026-10-25T18:40:00"
                )

                assertEquals(ReceiptRequestError.Unavailable, failure { repository.createReceipt(receipt) })
                assertEquals(1, server.requestCount)
                val saved = repository.createReceipt(receipt)
                val first = checkNotNull(server.takeRequest(1, TimeUnit.SECONDS))
                val second = checkNotNull(server.takeRequest(1, TimeUnit.SECONDS))
                val body = checkNotNull(second.body).utf8()
                val dto = Json.decodeFromString<CreateReceiptDto>(body)

                assertEquals("POST", second.method)
                assertEquals("/api/receipts", second.url.encodedPath)
                assertEquals("Bearer test-token", second.headers["Authorization"])
                assertEquals(checkNotNull(first.body).utf8(), body)
                assertEquals(receipt.id, dto.id)
                assertEquals(receipt.purchasedAt, dto.purchasedAt)
                assertFalse(body.contains("photo"))
                assertEquals(95L, saved.amountRub)
                assertEquals(listOf(saved), updates)
            }
        }
    }

    @Test
    fun loadsAndSavesReceiptByIdWithVersion() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(receiptResponse("Пятёрочка", 1))
            server.enqueue(receiptResponse("Другой магазин", 2))
            val updates = mutableListOf<Receipt>()
            createHistoryHttpClient(server.url("/api/").toString(), tokenProvider = { "test-token" }).use { client ->
                val repository = ReceiptApi(client, onReceiptSaved = { updates.add(it) })
                val original = repository.loadReceipt("demo/1")
                val saved = repository.saveReceipt(original.copy(shopName = "Другой магазин"))

                val get = checkNotNull(server.takeRequest(1, TimeUnit.SECONDS))
                val put = checkNotNull(server.takeRequest(1, TimeUnit.SECONDS))
                assertEquals("GET", get.method)
                assertEquals("PUT", put.method)
                assertEquals("/api/receipts/demo%2F1", get.url.encodedPath)
                assertEquals(get.url.encodedPath, put.url.encodedPath)
                assertEquals("Bearer test-token", get.headers["Authorization"])
                assertEquals("Bearer test-token", put.headers["Authorization"])
                assertEquals("application/json", put.headers["Content-Type"]?.substringBefore(';'))
                val body = Json.decodeFromString<UpdateReceiptDto>(checkNotNull(put.body).utf8())
                assertEquals(1L, body.version)
                assertEquals("Другой магазин", body.shopName)
                assertEquals(2L, saved.version)
                assertEquals(listOf(saved), updates)
            }
        }
    }

    @Test
    fun missingReceiptAndStaleWriteReturnTypedErrorsWithoutResendingWrite() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().code(404).build())
            server.enqueue(MockResponse.Builder().code(409).body("""{"code":"VERSION_CONFLICT"}""").build())
            createHistoryHttpClient(server.url("/api/").toString()).use { client ->
                val repository = ReceiptApi(client, onReceiptSaved = { error("Write was rejected") })
                assertEquals(ReceiptRequestError.NotFound, failure { repository.loadReceipt("missing") })
                val receipt = Receipt("1", "Магазин", "Москва", "Продукты", "25 окт. 2026")
                assertEquals(ReceiptRequestError.Conflict, failure { repository.saveReceipt(receipt) })
                assertEquals(2, server.requestCount)
            }
        }
    }

    @Test
    fun temporaryServerErrorDoesNotResendReceiptUpdate() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().code(503).build())
            server.enqueue(receiptResponse("Магазин", 2))
            createHistoryHttpClient(server.url("/api/").toString()).use { client ->
                val repository = ReceiptApi(client, onReceiptSaved = { error("Write was rejected") })
                val receipt = Receipt("demo/1", "Магазин", "Москва", "Продукты", "25 окт. 2026")

                assertEquals(ReceiptRequestError.Unavailable, failure { repository.saveReceipt(receipt) })
                assertEquals(1, server.requestCount)
                assertEquals("PUT", checkNotNull(server.takeRequest(1, TimeUnit.SECONDS)).method)
            }
        }
    }

    private suspend fun failure(action: suspend () -> Unit): ReceiptRequestError = try {
        action()
        error("Expected HTTP failure")
    } catch (error: ReceiptRequestException) {
        error.error
    }

    private fun receiptResponse(shop: String, version: Int) = MockResponse.Builder()
        .addHeader("Content-Type", "application/json")
        .body(
            """
            {
              "id":"demo/1","shop_name":"$shop","shop_address":"Москва",
              "category":"Продукты","date_text":"25 окт. 2026","month_index":9,"year":2026,
              "items":[{"id":"item","name":"Молоко","quantity":1,"price_rub":95}],"version":$version
            }
            """.trimIndent()
        )
        .build()
}
