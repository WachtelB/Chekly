package com.nordix.chekly

import android.app.Application
import com.nordix.chekly.data.BudgetLimitsRepository
import com.nordix.chekly.data.LocalReceiptStore
import com.nordix.chekly.data.ReceiptDataSource
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.data.network.NetworkReceiptRepository

class CheklyApplication : Application() {
    internal val receipts: ReceiptDataSource by lazy {
        if (BuildConfig.HISTORY_API_URL.isEmpty()) ReceiptRepository else NetworkReceiptRepository
    }

    override fun onCreate() {
        super.onCreate()
        BudgetLimitsRepository.initialize(this)
        if (BuildConfig.HISTORY_API_URL.isEmpty()) {
            ReceiptRepository.initialize(LocalReceiptStore(this))
        }
    }

    internal fun updateHistoryToken(token: String) {
        if (BuildConfig.HISTORY_API_URL.isNotEmpty()) NetworkReceiptRepository.updateToken(token)
    }
}
