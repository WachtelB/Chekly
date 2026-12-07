package com.nordix.chekly

import android.app.Application
import android.util.Log
import androidx.room.Room
import com.nordix.chekly.data.CachedReceiptRepository
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.data.ReceiptDataSource
import com.nordix.chekly.data.local.LocalReceiptStore
import com.nordix.chekly.data.local.ReceiptDatabase
import com.nordix.chekly.data.network.NetworkReceiptRepository
import com.nordix.chekly.data.network.createHistoryHttpClient
import java.util.concurrent.atomic.AtomicReference

class CheklyApplication : Application() {
    private val historyToken = AtomicReference("chekly-demo")

    internal val historyCache by lazy {
        if (BuildConfig.HISTORY_API_URL.isEmpty()) null
        else LocalReceiptStore(
            Room.databaseBuilder(
                this,
                ReceiptDatabase::class.java,
                noBackupFilesDir.resolve("history_cache.db").absolutePath
            ).build().receiptDao()
        )
    }

    internal val historyReceipts: ReceiptDataSource by lazy {
        val cache = historyCache ?: return@lazy ReceiptRepository
        val network = NetworkReceiptRepository(
            client = createHistoryHttpClient(BuildConfig.HISTORY_API_URL, tokenProvider = historyToken::get),
            logRequest = { message -> if (BuildConfig.DEBUG) Log.d("CheklyNetwork", message) }
        )
        CachedReceiptRepository(network, cache, ReceiptRepository::publishSavedReceipt)
    }

    internal fun updateHistoryToken(token: String) {
        historyToken.set(token)
    }
}
