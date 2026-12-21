package com.nordix.chekly

import android.app.Application
import com.nordix.chekly.data.local.ReceiptDatabase
import com.nordix.chekly.data.network.HistorySession
import com.nordix.chekly.data.repository.BudgetLimitsRepository
import com.nordix.chekly.data.repository.ReceiptRepository
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class CheklyApplication : Application() {
    @Inject internal lateinit var historySession: HistorySession
    @Inject internal lateinit var receiptsProvider: Lazy<ReceiptRepository>
    @Inject internal lateinit var budgetLimitsProvider: Lazy<BudgetLimitsRepository>
    @Inject internal lateinit var receiptDatabaseProvider: Lazy<ReceiptDatabase>

    internal val receipts get() = receiptsProvider.get()
    internal val budgetLimits get() = budgetLimitsProvider.get()
    internal val receiptDatabase get() = receiptDatabaseProvider.get()

    override fun onCreate() {
        super.onCreate()
        historySession.watchPendingChanges()
    }
}
