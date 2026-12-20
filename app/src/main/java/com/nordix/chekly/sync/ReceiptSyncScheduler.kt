package com.nordix.chekly.sync

import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import com.nordix.chekly.data.local.dao.ReceiptSyncRunDao
import com.nordix.chekly.data.local.entity.ReceiptSyncRunEntity
import com.nordix.chekly.data.model.sync.ReceiptSyncStage
import com.nordix.chekly.data.model.SelectedPeriod
import com.nordix.chekly.data.model.sync.ReceiptBudgetCheck
import com.nordix.chekly.history.domain.HistoryBackgroundSync
import com.nordix.chekly.history.domain.HistoryBackgroundSyncState
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal const val SYNC_MONTH = "sync_month"
internal const val SYNC_YEAR = "sync_year"
internal const val SYNC_REQUESTED_AT = "sync_requested_at"
internal const val SYNC_BACKOFF_SECONDS = 30L
internal const val SYNC_CHECK_BUDGET = "sync_check_budget"
internal const val SYNC_RUN_ID = "sync_run_id"

private const val UNIQUE_SYNC_WORK = "receipt_sync"
private const val SYNC_LOG_TAG = "ReceiptSync"

internal class ReceiptSyncScheduler(
    private val workManager: WorkManager,
    private val runs: ReceiptSyncRunDao,
    private val scope: CoroutineScope
) : HistoryBackgroundSync {
    private val workInfos = workManager.getWorkInfosForUniqueWorkFlow(UNIQUE_SYNC_WORK)

    override val state = combine(runs.observeLatest(), workInfos) { run, infos ->
        if (run == null) return@combine null
        val workState = infos.find { it.id.toString() == run.workId }?.state
        val current = when {
            infos.any { it.belongsTo(run.workId) && it.state == WorkInfo.State.CANCELLED } ->
                run.copy(stage = ReceiptSyncStage.Cancelled, failure = null)
            workState == WorkInfo.State.ENQUEUED && run.stage != ReceiptSyncStage.Retrying ->
                run.copy(stage = ReceiptSyncStage.Queued)
            else -> run
        }
        HistoryBackgroundSyncState(
            stage = current.stage,
            failure = current.failure,
            budget = current.budgetSpentRub?.let { ReceiptBudgetCheck(it, current.budgetLimitRub) }
        )
    }

    override fun requestSync() {
        scope.launch { enqueueSync() }
    }

    override fun cancelSync() {
        scope.launch {
            val run = runs.latest() ?: return@launch
            val active = workInfos.first().firstOrNull {
                it.belongsTo(run.workId) && !it.state.isFinished && it.state != WorkInfo.State.BLOCKED
            } ?: return@launch
            workManager.cancelWorkById(active.id).await()
            if (workInfos.first().any { it.belongsTo(run.workId) && it.state == WorkInfo.State.CANCELLED }) {
                runs.updateStage(run.workId, ReceiptSyncStage.Cancelled)
            }
        }
    }

    suspend fun watchPendingChanges(hasPendingChanges: suspend () -> Boolean) {
        workInfos.collect { infos ->
            if (infos.any { !it.state.isFinished }) return@collect
            val lastRun = runs.latest()
            val states = lastRun?.let { run -> infos.filter { it.belongsTo(run.workId) }.map { it.state } }.orEmpty()
            when {
                WorkInfo.State.CANCELLED in states && lastRun?.stage != ReceiptSyncStage.Cancelled ->
                    lastRun?.let { runs.updateStage(it.workId, ReceiptSyncStage.Cancelled) }
                WorkInfo.State.FAILED in states && lastRun?.stage != ReceiptSyncStage.Failed ->
                    lastRun?.let { runs.updateStage(it.workId, ReceiptSyncStage.Failed) }
                (lastRun == null || lastRun.stage == ReceiptSyncStage.Succeeded) && hasPendingChanges() ->
                    enqueueSync()
            }
        }
    }

    private suspend fun enqueueSync() {
        val period = SelectedPeriod.current()
        val requestedAt = System.currentTimeMillis()
        val request = OneTimeWorkRequestBuilder<SyncReceiptsWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, SYNC_BACKOFF_SECONDS, TimeUnit.SECONDS)
            .setInputData(workDataOf(
                SYNC_MONTH to period.monthIndex,
                SYNC_YEAR to period.year,
                SYNC_REQUESTED_AT to requestedAt,
                SYNC_CHECK_BUDGET to true
            ))
            .build()
        val runId = request.id.toString()
        val budgetCheck = OneTimeWorkRequestBuilder<CheckBudgetAlertWorker>()
            .setInputData(workDataOf(SYNC_RUN_ID to runId))
            .addTag(runId)
            .build()

        try {
            workManager.beginUniqueWork(UNIQUE_SYNC_WORK, ExistingWorkPolicy.KEEP, request)
                .then(budgetCheck).enqueue().await()
            if (workManager.getWorkInfoByIdFlow(request.id).first() != null) {
                runs.insertIfMissing(ReceiptSyncRunEntity(runId, period.monthIndex, period.year, requestedAt))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Log.e(SYNC_LOG_TAG, "Could not enqueue receipt sync")
        }
    }

    private fun WorkInfo.belongsTo(runId: String): Boolean = id.toString() == runId || runId in tags
}
