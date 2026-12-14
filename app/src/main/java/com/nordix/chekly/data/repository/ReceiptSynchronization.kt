package com.nordix.chekly.data.repository

import com.nordix.chekly.data.model.PendingReceiptChange
import com.nordix.chekly.data.model.Receipt
import com.nordix.chekly.data.model.ReceiptRequestError
import com.nordix.chekly.data.model.ReceiptRequestException
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val RETRY_DELAY = 30.seconds

internal class ReceiptSynchronization(
    private val remote: ReceiptRemoteDataSource,
    private val local: ReceiptLocalDataSource,
    private val confirm: suspend (PendingReceiptChange, Receipt) -> Unit
) {
    private val requests = Channel<Unit>(Channel.CONFLATED)

    fun requestSync() {
        requests.trySend(Unit)
    }

    fun start(scope: CoroutineScope) {
        requestSync()
        scope.launch {
            for (request in requests) {
                val retryAfter = syncPending()
                if (retryAfter != null) {
                    delay(retryAfter)
                    requestSync()
                }
            }
        }
    }

    internal suspend fun syncPending(): Duration? {
        for (id in local.pendingDeletions()) {
            try {
                remote.deleteReceipt(id)
            } catch (failure: IOException) {
                when (val error = (failure as? ReceiptRequestException)?.error) {
                    ReceiptRequestError.NotFound -> Unit
                    ReceiptRequestError.Unauthorized -> return null
                    is ReceiptRequestError.RateLimited -> return maxOf(RETRY_DELAY, error.retryAfter)
                    else -> return RETRY_DELAY
                }
            }
            local.confirmDeletion(id)
        }
        val blockedReceipts = mutableSetOf<String>()
        for (change in local.pendingChanges()) {
            if (local.isDeleted(change.receipt.id)) continue
            if (change.receipt.id in blockedReceipts) continue
            try {
                confirm(change, send(change))
            } catch (failure: IOException) {
                when (val error = (failure as? ReceiptRequestException)?.error) {
                    ReceiptRequestError.Conflict, ReceiptRequestError.NotFound, ReceiptRequestError.InvalidData -> {
                        local.markConflict(change)
                        blockedReceipts.add(change.receipt.id)
                    }
                    ReceiptRequestError.Unauthorized -> return null
                    is ReceiptRequestError.RateLimited -> return maxOf(RETRY_DELAY, error.retryAfter)
                    else -> return RETRY_DELAY
                }
            }
        }
        return null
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
