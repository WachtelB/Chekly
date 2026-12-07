package com.nordix.chekly

import android.app.Application
import android.util.Log
import androidx.room.Room
import com.nordix.chekly.data.CachedReceiptRepository
import com.nordix.chekly.data.HistoryReceiptRepository
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.data.local.HistoryPreferences
import com.nordix.chekly.data.local.LocalReceiptStore
import com.nordix.chekly.data.local.MIGRATION_1_2
import com.nordix.chekly.data.local.ReceiptDatabase
import com.nordix.chekly.data.network.NetworkReceiptRepository
import com.nordix.chekly.data.network.createHistoryHttpClient
import com.nordix.chekly.data.network.observeHistoryConnection
import kotlinx.coroutines.flow.flowOf
import java.util.concurrent.atomic.AtomicReference

class CheklyApplication : Application() {
    private val historyToken = AtomicReference("chekly-demo")
    internal val historyPreferences by lazy { HistoryPreferences(this) }
    internal val historyOnline by lazy {
        if (BuildConfig.HISTORY_API_URL.isEmpty()) flowOf(true) else observeHistoryConnection()
    }

    internal val historyReceipts: HistoryReceiptRepository by lazy {
        if (BuildConfig.HISTORY_API_URL.isEmpty()) return@lazy ReceiptRepository
        val cache = LocalReceiptStore(
            Room.databaseBuilder(
                this,
                ReceiptDatabase::class.java,
                noBackupFilesDir.resolve("history_cache.db").absolutePath
            ).addMigrations(MIGRATION_1_2).build().receiptDao()
        )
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
