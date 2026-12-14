package com.nordix.chekly.data.repository.impl

import com.nordix.chekly.data.model.sync.PendingReceiptChange
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.repository.datasource.ReceiptLocalDataSource
import com.nordix.chekly.data.repository.datasource.ReceiptRemoteDataSource
import java.io.IOException

internal class ReceiptSynchronization(
    private val remote: ReceiptRemoteDataSource,
    private val local: ReceiptLocalDataSource,
    private val confirm: suspend (PendingReceiptChange, Receipt) -> Unit
) {
    suspend fun syncPending(): ReceiptRequestError? {
        for (id in local.pendingDeletions()) {
            try {
                remote.deleteReceipt(id)
            } catch (failure: IOException) {
                val error = (failure as? ReceiptRequestException)?.error ?: ReceiptRequestError.Unavailable
                if (error != ReceiptRequestError.NotFound) return error
            }
            local.confirmDeletion(id)
        }
        val blockedReceipts = mutableSetOf<String>()
        var firstConflict: ReceiptRequestError? = null
        for (change in local.pendingChanges()) {
            if (change.receipt.id in blockedReceipts || local.isDeleted(change.receipt.id)) continue
            try {
                confirm(change, send(change))
            } catch (failure: IOException) {
                val error = (failure as? ReceiptRequestException)?.error ?: ReceiptRequestError.Unavailable
                when (error) {
                    ReceiptRequestError.Conflict, ReceiptRequestError.NotFound, ReceiptRequestError.InvalidData -> {
                        local.markConflict(change)
                        blockedReceipts.add(change.receipt.id)
                        if (firstConflict == null) firstConflict = error
                    }
                    else -> return error
                }
            }
        }
        return firstConflict
    }

    private suspend fun send(change: PendingReceiptChange): Receipt {
        val receipt = change.receipt
        if (change.isCreation) {
            val created = remote.createReceipt(receipt)
            if (created.version != receipt.version) throw ReceiptRequestException(ReceiptRequestError.Conflict)
            return created
        }

        val updated = try {
            remote.saveReceipt(receipt)
        } catch (failure: ReceiptRequestException) {
            if (failure.error != ReceiptRequestError.Conflict) throw failure
            val latest = remote.loadReceipt(receipt.id)
            if (latest.copy(version = receipt.version, purchasedAt = receipt.purchasedAt) != receipt) throw failure
            latest
        }
        if (updated.version != receipt.version + 1) throw ReceiptRequestException(ReceiptRequestError.Conflict)
        return updated
    }
}
