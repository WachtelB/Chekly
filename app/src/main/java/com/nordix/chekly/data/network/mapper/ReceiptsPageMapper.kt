package com.nordix.chekly.data.network.mapper

import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.search.ReceiptSearchResponse
import com.nordix.chekly.data.network.dto.ReceiptsPageDto

internal object ReceiptsPageMapper {
    fun toDomain(page: ReceiptsPageDto): ReceiptSearchResponse = with(page) {
        if (totalSpentRub < 0 || nextCursor?.isBlank() == true) {
            throw ReceiptRequestException(ReceiptRequestError.InvalidData)
        }
        ReceiptSearchResponse(items.map(ReceiptMapper::toDomain), hasAnyInPeriod, totalSpentRub, nextCursor)
    }
}
