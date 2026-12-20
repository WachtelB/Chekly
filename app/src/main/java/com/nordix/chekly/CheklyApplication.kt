package com.nordix.chekly

import android.app.Application
import android.util.Log
import androidx.room.Room
import com.nordix.chekly.data.local.DataStoreHistorySettingsRepository
import com.nordix.chekly.data.local.MIGRATION_1_2
import com.nordix.chekly.data.local.MIGRATION_2_3
import com.nordix.chekly.data.local.MIGRATION_3_6
import com.nordix.chekly.data.local.MIGRATION_4_6
import com.nordix.chekly.data.local.MIGRATION_5_6
import com.nordix.chekly.data.local.ReceiptDatabase
import com.nordix.chekly.data.local.RoomReceiptLocalDataSource
import com.nordix.chekly.data.network.KtorReceiptRemoteDataSource
import com.nordix.chekly.data.network.createHistoryHttpClient
import com.nordix.chekly.data.network.observeHistoryConnection
import com.nordix.chekly.data.repository.BudgetLimitsRepository
import com.nordix.chekly.data.repository.FileReceiptPhotoRepository
import com.nordix.chekly.data.repository.HistorySettingsRepository
import com.nordix.chekly.data.repository.InMemoryPeriodRepository
import com.nordix.chekly.data.repository.LocalBudgetLimitsRepository
import com.nordix.chekly.data.repository.LocalReceiptRepository
import com.nordix.chekly.data.repository.OfflineFirstReceiptRepository
import com.nordix.chekly.data.repository.PeriodRepository
import com.nordix.chekly.data.repository.ReceiptPhotoRepository
import com.nordix.chekly.data.repository.ReceiptRepository
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.flowOf

private const val HISTORY_TOKEN = "chekly-demo"
private const val NETWORK_LOG_TAG = "CheklyNetwork"

class CheklyApplication : Application() {
    private val synchronizationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val historyToken = AtomicReference(HISTORY_TOKEN)

    internal val periods: PeriodRepository by lazy { InMemoryPeriodRepository() }
    internal val budgetLimits: BudgetLimitsRepository by lazy { LocalBudgetLimitsRepository(this) }
    internal val receiptPhotos: ReceiptPhotoRepository by lazy { FileReceiptPhotoRepository(this) }
    internal val historySettings: HistorySettingsRepository by lazy { DataStoreHistorySettingsRepository(this) }
    internal val historyOnline by lazy {
        if (BuildConfig.HISTORY_API_URL.isEmpty()) flowOf(true) else observeHistoryConnection()
    }

    internal val receipts: ReceiptRepository by lazy {
        val baseUrl = BuildConfig.HISTORY_API_URL
        if (baseUrl.isEmpty()) {
            LocalReceiptRepository(this)
        } else {
            val database = Room.databaseBuilder(
                this,
                ReceiptDatabase::class.java,
                noBackupFilesDir.resolve("history_cache.db").absolutePath
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_6, MIGRATION_4_6, MIGRATION_5_6)
                .build()
            val remote = KtorReceiptRemoteDataSource(
                clientProvider = { createHistoryHttpClient(baseUrl, tokenProvider = historyToken::get) },
                logRequest = { message -> if (BuildConfig.DEBUG) Log.d(NETWORK_LOG_TAG, message) }
            )
            OfflineFirstReceiptRepository(remote, RoomReceiptLocalDataSource(database.receiptDao())).also {
                it.startSynchronization(synchronizationScope)
            }
        }
    }

    internal fun updateHistoryToken(token: String) {
        historyToken.set(token)
        (receipts as? OfflineFirstReceiptRepository)?.requestSync()
    }
}
