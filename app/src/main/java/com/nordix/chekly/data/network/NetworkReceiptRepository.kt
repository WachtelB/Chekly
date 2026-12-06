package com.nordix.chekly.data.network

import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptDataSource
import com.nordix.chekly.data.ReceiptRequestError
import com.nordix.chekly.data.ReceiptRequestException
import com.nordix.chekly.data.ReceiptSearchResponse
import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.SelectedPeriod
import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.client.request.preparePut
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.HttpStatement
import io.ktor.http.ContentType
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.net.SocketTimeoutException

internal class NetworkReceiptRepository(
    private val client: HttpClient,
    private val onReceiptSaved: (Receipt) -> Unit = {},
    private val logRequest: (String) -> Unit = {}
) : ReceiptDataSource {
    override suspend fun searchReceipts(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        cursor: String?
    ): ReceiptSearchResponse {
        val sort = when (sortOrder) {
            ReceiptSortOrder.BY_DATE_DESC -> "date_desc"
            ReceiptSortOrder.BY_AMOUNT_DESC -> "amount_desc"
            ReceiptSortOrder.BY_AMOUNT_ASC -> "amount_asc"
        }

        return execute(
            "GET /api/receipts",
            client.prepareGet("receipts") {
                parameter("month", period.monthIndex + 1)
                parameter("year", period.year)
                parameter("q", query)
                parameter("category", category)
                parameter("sort", sort)
                parameter("cursor", cursor)
                parameter("limit", 2)
            }
        ) { it.body<ReceiptsPageDto>().toDomain() }
    }

    override suspend fun loadReceipt(id: String): Receipt = execute(
        "GET /api/receipts/{id}",
        client.prepareGet("receipts") { url { appendPathSegments(id, encodeSlash = true) } }
    ) { it.body<ReceiptDto>().toDomain().checkId(id) }

    override suspend fun saveReceipt(receipt: Receipt): Receipt {
        val saved = execute(
            "PUT /api/receipts/{id}",
            client.preparePut("receipts") {
                url { appendPathSegments(receipt.id, encodeSlash = true) }
                contentType(ContentType.Application.Json)
                setBody(receipt.toUpdateDto())
            }
        ) { it.body<ReceiptDto>().toDomain().checkId(receipt.id) }
        onReceiptSaved(saved)
        return saved
    }

    private fun Receipt.checkId(requestedId: String): Receipt {
        if (id != requestedId) throw ReceiptRequestException(ReceiptRequestError.InvalidData)
        return this
    }

    private suspend fun <T> execute(
        operation: String,
        request: HttpStatement,
        decode: suspend (HttpResponse) -> T
    ): T = try {
        request.execute { response ->
            logRequest("$operation → HTTP ${response.status.value}")
            if (!response.status.isSuccess()) {
                throw ReceiptRequestException(response.toReceiptRequestError())
            }
            decode(response)
        }
    } catch (failure: Exception) {
        currentCoroutineContext().ensureActive()
        val error = when (failure) {
            is ReceiptRequestException -> failure.error
            is ContentConvertException, is NoTransformationFoundException -> ReceiptRequestError.InvalidData
            is HttpRequestTimeoutException, is SocketTimeoutException -> ReceiptRequestError.Timeout
            is IOException -> ReceiptRequestError.Unavailable
            else -> throw failure
        }
        when (error) {
            ReceiptRequestError.InvalidData -> logRequest("$operation → INVALID_DATA")
            ReceiptRequestError.Timeout -> logRequest("$operation → TIMEOUT")
            ReceiptRequestError.Unavailable -> if (failure !is ReceiptRequestException) {
                logRequest("$operation → CONNECTION_ERROR")
            }
            else -> Unit
        }
        throw ReceiptRequestException(error)
    }
}
