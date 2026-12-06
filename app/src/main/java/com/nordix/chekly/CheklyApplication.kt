package com.nordix.chekly

import android.app.Application
import android.util.Log
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.data.ReceiptDataSource
import com.nordix.chekly.data.network.NetworkReceiptRepository
import com.nordix.chekly.data.network.createHistoryHttpClient
import java.util.concurrent.atomic.AtomicReference

class CheklyApplication : Application() {
    private val historyToken = AtomicReference("chekly-demo")

    internal val historyReceipts: ReceiptDataSource by lazy {
        val baseUrl = BuildConfig.HISTORY_API_URL
        if (baseUrl.isEmpty()) {
            ReceiptRepository
        } else {
            NetworkReceiptRepository(
                client = createHistoryHttpClient(baseUrl, tokenProvider = historyToken::get),
                onReceiptSaved = ReceiptRepository::publishSavedReceipt,
                logRequest = { message ->
                    if (BuildConfig.DEBUG) Log.d("CheklyNetwork", message)
                }
            )
        }
    }

    internal fun updateHistoryToken(token: String) {
        historyToken.set(token)
    }
}
