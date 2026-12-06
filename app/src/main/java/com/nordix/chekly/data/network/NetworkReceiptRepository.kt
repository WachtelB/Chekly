package com.nordix.chekly.data.network

import com.nordix.chekly.data.ReceiptSearchResponse
import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.ReceiptsDataSource
import com.nordix.chekly.data.SelectedPeriod
import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.serialization.ContentConvertException
import java.io.IOException

internal class NetworkReceiptRepository(private val client: HttpClient) : ReceiptsDataSource {
    override suspend fun searchReceipts(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder
    ): ReceiptSearchResponse {
        val sort = when (sortOrder) {
            ReceiptSortOrder.BY_DATE_DESC -> "date_desc"
            ReceiptSortOrder.BY_AMOUNT_DESC -> "amount_desc"
            ReceiptSortOrder.BY_AMOUNT_ASC -> "amount_asc"
        }

        try {
            val page = client.get("receipts") {
                parameter("month", period.monthIndex + 1)
                parameter("year", period.year)
                parameter("q", query)
                parameter("category", category)
                parameter("sort", sort)
                parameter("limit", 2)
            }.body<ReceiptsPageDto>()
            return page.toDomain()
        } catch (error: ResponseException) {
            throw IOException(error)
        } catch (error: ContentConvertException) {
            throw IOException(error)
        } catch (error: NoTransformationFoundException) {
            throw IOException(error)
        }
    }
}
