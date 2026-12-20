package com.nordix.chekly.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nordix.chekly.CheklyApplication
import com.nordix.chekly.data.local.entity.ReceiptSyncRunEntity
import com.nordix.chekly.data.model.MONTHS_PER_YEAR
import com.nordix.chekly.data.model.error.ReceiptRequestError
import com.nordix.chekly.data.model.error.ReceiptRequestException
import com.nordix.chekly.data.model.sync.ReceiptSyncFailure
import com.nordix.chekly.data.model.sync.ReceiptSyncStage
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.repository.impl.OfflineFirstReceiptRepository
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

private const val MAX_SYNC_ATTEMPTS = 3

internal class SyncReceiptsWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val application = applicationContext as CheklyApplication
        val repository = application.receipts as? OfflineFirstReceiptRepository ?: return Result.failure()
        val month = inputData.getInt(SYNC_MONTH, -1)
        val year = inputData.getInt(SYNC_YEAR, 0)
        if (month !in 0 until MONTHS_PER_YEAR || year <= 0) return Result.failure()

        val runs = application.receiptDatabase.receiptSyncRunDao()
        val run = ReceiptSyncRunEntity(
            workId = id.toString(),
            monthIndex = month,
            year = year,
            requestedAtMillis = inputData.getLong(SYNC_REQUESTED_AT, 0L),
            stage = ReceiptSyncStage.Uploading,
            attempt = runAttemptCount + 1
        )
        runs.save(run)

        val failure = try {
            repository.syncPending()?.let { throw ReceiptRequestException(it) }
            runs.save(run.copy(stage = ReceiptSyncStage.Downloading))
            repository.refreshPeriod(SelectedPeriod(month, year))
            null
        } catch (error: IOException) {
            (error as? ReceiptRequestException)?.error ?: ReceiptRequestError.Unavailable
        }

        if (failure == null) {
            val stage = if (inputData.getBoolean(SYNC_CHECK_BUDGET, false)) {
                ReceiptSyncStage.CheckingBudget
            } else {
                ReceiptSyncStage.Succeeded
            }
            runs.save(run.copy(stage = stage))
            return Result.success()
        }

        val retry = run.attempt < MAX_SYNC_ATTEMPTS && canRetry(failure)
        val stage = if (retry) ReceiptSyncStage.Retrying else ReceiptSyncStage.Failed
        runs.save(run.copy(stage = stage, failure = failure.toSyncFailure()))
        return if (retry) Result.retry() else Result.failure()
    }

    private fun canRetry(error: ReceiptRequestError): Boolean = when (error) {
        ReceiptRequestError.Offline, ReceiptRequestError.Timeout, ReceiptRequestError.Unavailable -> true
        is ReceiptRequestError.RateLimited -> error.retryAfter <= (SYNC_BACKOFF_SECONDS * (1 shl runAttemptCount)).seconds
        else -> false
    }

    private fun ReceiptRequestError.toSyncFailure(): ReceiptSyncFailure = when (this) {
        ReceiptRequestError.Offline -> ReceiptSyncFailure.Offline
        ReceiptRequestError.Timeout -> ReceiptSyncFailure.Timeout
        ReceiptRequestError.Unauthorized -> ReceiptSyncFailure.Unauthorized
        ReceiptRequestError.NotFound -> ReceiptSyncFailure.NotFound
        ReceiptRequestError.Conflict -> ReceiptSyncFailure.Conflict
        ReceiptRequestError.InvalidData -> ReceiptSyncFailure.InvalidData
        is ReceiptRequestError.RateLimited -> ReceiptSyncFailure.RateLimited
        ReceiptRequestError.Unavailable -> ReceiptSyncFailure.Unavailable
    }
}
