package com.nordix.chekly.data.network

import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.search.ReceiptSearchResponse
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.network.dto.ReceiptDto
import com.nordix.chekly.data.network.dto.ReceiptsPageDto
import com.nordix.chekly.data.network.mapper.ReceiptMapper
import com.nordix.chekly.data.network.mapper.ReceiptsPageMapper
import com.nordix.chekly.data.repository.datasource.ReceiptRemoteDataSource
import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareDelete
import io.ktor.client.request.prepareGet
import io.ktor.client.request.preparePost
import io.ktor.client.request.preparePut
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.HttpStatement
import io.ktor.http.ContentType
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val PAGE_SIZE = 2

internal class KtorReceiptRemoteDataSource(
    clientProvider: () -> HttpClient,
    private val logRequest: (String) -> Unit = {}
) : ReceiptRemoteDataSource {
    private val client by lazy(clientProvider)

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

        return execute("GET /api/receipts", request = {
            prepareGet("receipts") {
                parameter("month", period.monthIndex + 1)
                parameter("year", period.year)
                parameter("q", query)
                parameter("category", category)
                parameter("sort", sort)
                parameter("cursor", cursor)
                parameter("limit", PAGE_SIZE)
            }
        }) { ReceiptsPageMapper.toDomain(it.body<ReceiptsPageDto>()) }
    }

    override suspend fun loadReceipt(id: String): Receipt = execute("GET /api/receipts/{id}", request = {
        prepareGet("receipts") { url { appendPathSegments(id, encodeSlash = true) } }
    }) { ReceiptMapper.toDomain(it.body<ReceiptDto>()).checkId(id) }

    override suspend fun saveReceipt(receipt: Receipt): Receipt = execute("PUT /api/receipts/{id}", request = {
        preparePut("receipts") {
            url { appendPathSegments(receipt.id, encodeSlash = true) }
            contentType(ContentType.Application.Json)
            setBody(ReceiptMapper.toUpdateDto(receipt))
        }
    }) { ReceiptMapper.toDomain(it.body<ReceiptDto>()).checkId(receipt.id) }

    override suspend fun createReceipt(receipt: Receipt): Receipt = execute("POST /api/receipts", request = {
        preparePost("receipts") {
            contentType(ContentType.Application.Json)
            setBody(ReceiptMapper.toCreateDto(receipt))
        }
    }) { ReceiptMapper.toDomain(it.body<ReceiptDto>()).checkId(receipt.id) }

    override suspend fun deleteReceipt(id: String) = execute("DELETE /api/receipts/{id}", request = {
        prepareDelete("receipts") { url { appendPathSegments(id, encodeSlash = true) } }
    }) { }

    private fun Receipt.checkId(requestedId: String): Receipt {
        if (id != requestedId) throw ReceiptRequestException(ReceiptRequestError.InvalidData)
        return this
    }

    private suspend fun <T> execute(
        operation: String,
        request: suspend HttpClient.() -> HttpStatement,
        decode: suspend (HttpResponse) -> T
    ): T = withContext(Dispatchers.IO) {
        try {
            client.request().execute { response ->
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
                is IOException -> ReceiptRequestError.Offline
                else -> throw failure
            }
            when (error) {
                ReceiptRequestError.InvalidData -> logRequest("$operation → INVALID_DATA")
                ReceiptRequestError.Timeout -> logRequest("$operation → TIMEOUT")
                ReceiptRequestError.Offline -> logRequest("$operation → CONNECTION_ERROR")
                else -> Unit
            }
            throw ReceiptRequestException(error)
        }
    }
}
