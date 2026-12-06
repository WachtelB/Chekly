package com.nordix.chekly.data.network

import com.nordix.chekly.data.ReceiptRequestError
import com.nordix.chekly.data.ReceiptRequestException
import com.nordix.chekly.data.ReceiptSearchResponse
import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.ReceiptsDataSource
import com.nordix.chekly.data.SelectedPeriod
import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.net.SocketTimeoutException

internal class NetworkReceiptRepository(private val client: HttpClient) : ReceiptsDataSource {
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

        return try {
            client.prepareGet("receipts") {
                parameter("month", period.monthIndex + 1)
                parameter("year", period.year)
                parameter("q", query)
                parameter("category", category)
                parameter("sort", sort)
                parameter("cursor", cursor)
                parameter("limit", 2)
            }.execute { response ->
                if (!response.status.isSuccess()) {
                    throw ReceiptRequestException(response.toReceiptRequestError())
                }
                response.body<ReceiptsPageDto>().toDomain()
            }
        } catch (_: ContentConvertException) {
            throw ReceiptRequestException(ReceiptRequestError.InvalidData)
        } catch (_: NoTransformationFoundException) {
            throw ReceiptRequestException(ReceiptRequestError.InvalidData)
        } catch (error: IOException) {
            currentCoroutineContext().ensureActive()
            throw when (error) {
                is ReceiptRequestException -> error
                is HttpRequestTimeoutException, is SocketTimeoutException -> ReceiptRequestException(ReceiptRequestError.Timeout)
                else -> ReceiptRequestException(ReceiptRequestError.Unavailable)
            }
        }
    }
}
