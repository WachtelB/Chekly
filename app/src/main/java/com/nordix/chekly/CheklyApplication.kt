package com.nordix.chekly

import android.app.Application
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.data.ReceiptsDataSource
import com.nordix.chekly.data.network.NetworkReceiptRepository
import com.nordix.chekly.data.network.createHistoryHttpClient
import java.util.concurrent.atomic.AtomicReference

class CheklyApplication : Application() {
    private val historyToken = AtomicReference("chekly-demo")

    internal val historyReceipts: ReceiptsDataSource by lazy {
        val baseUrl = BuildConfig.HISTORY_API_URL
        if (baseUrl.isEmpty()) {
            ReceiptRepository
        } else {
            NetworkReceiptRepository(createHistoryHttpClient(baseUrl, tokenProvider = historyToken::get))
        }
    }

    internal fun updateHistoryToken(token: String) {
        historyToken.set(token)
    }
}
