package com.nordix.chekly.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nordix.chekly.CheklyApplication
import com.nordix.chekly.data.model.sync.ReceiptBudgetCheck
import com.nordix.chekly.data.model.sync.ReceiptSyncFailure
import com.nordix.chekly.data.model.sync.ReceiptSyncStage
import com.nordix.chekly.data.model.SelectedPeriod
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first

internal class CheckBudgetAlertWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val application = applicationContext as CheklyApplication
        val workId = inputData.getString(SYNC_RUN_ID) ?: return Result.failure()
        val runs = application.receiptDatabase.receiptSyncRunDao()
        val run = runs.find(workId) ?: return Result.failure()
        if (run.stage == ReceiptSyncStage.Succeeded) return Result.success()
        if (run.stage != ReceiptSyncStage.CheckingBudget) return Result.failure()

        val budget = if (run.budgetSpentRub != null) {
            ReceiptBudgetCheck(run.budgetSpentRub, run.budgetLimitRub)
        } else {
            val period = SelectedPeriod(run.monthIndex, run.year)
            val result = try {
                val limits = application.budgetLimits.loadMonthlyLimits(period.monthIndex, period.year)
                val receipts = application.receipts.observeForPeriod(period).first()
                ReceiptBudgetCheck.calculate(receipts, limits)
            } catch (_: IOException) {
                runs.finishBudgetCheck(workId, ReceiptSyncStage.Failed, ReceiptSyncFailure.BudgetUnavailable)
                return Result.failure()
            }
            if (runs.saveBudget(workId, result.spentRub, result.limitRub) == 0) return Result.failure()
            result
        }

        currentCoroutineContext().ensureActive()
        showReceiptSyncNotification(applicationContext, workId, budget)
        runs.finishBudgetCheck(workId, ReceiptSyncStage.Succeeded)
        return Result.success()
    }
}
