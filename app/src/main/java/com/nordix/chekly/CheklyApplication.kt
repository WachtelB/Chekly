package com.nordix.chekly

import android.app.Application
import android.util.Log
import androidx.room.Room
import androidx.work.WorkManager
import com.nordix.chekly.data.local.prefs.DataStoreHistorySettingsRepository
import com.nordix.chekly.data.local.MIGRATION_1_2
import com.nordix.chekly.data.local.MIGRATION_2_3
import com.nordix.chekly.data.local.MIGRATION_3_4
import com.nordix.chekly.data.local.MIGRATION_4_5
import com.nordix.chekly.data.local.MIGRATION_4_7
import com.nordix.chekly.data.local.MIGRATION_5_7
import com.nordix.chekly.data.local.MIGRATION_6_7
import com.nordix.chekly.data.local.ReceiptDatabase
import com.nordix.chekly.data.local.RoomReceiptLocalDataSource
import com.nordix.chekly.data.network.KtorReceiptRemoteDataSource
import com.nordix.chekly.data.network.createHistoryHttpClient
import com.nordix.chekly.data.network.observeHistoryConnection
import com.nordix.chekly.data.repository.BudgetLimitsRepository
import com.nordix.chekly.data.repository.impl.FileReceiptPhotoRepository
import com.nordix.chekly.data.repository.HistorySettingsRepository
import com.nordix.chekly.data.repository.impl.InMemoryPeriodRepository
import com.nordix.chekly.data.repository.impl.LocalBudgetLimitsRepository
import com.nordix.chekly.data.repository.impl.LocalReceiptRepository
import com.nordix.chekly.data.repository.impl.OfflineFirstReceiptRepository
import com.nordix.chekly.data.repository.PeriodRepository
import com.nordix.chekly.data.repository.ReceiptPhotoRepository
import com.nordix.chekly.data.repository.ReceiptRepository
import com.nordix.chekly.sync.ReceiptSyncScheduler
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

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

    internal val receiptDatabase by lazy {
        Room.databaseBuilder(
            this,
            ReceiptDatabase::class.java,
            noBackupFilesDir.resolve("history_cache.db").absolutePath
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_4_7, MIGRATION_5_7, MIGRATION_6_7)
            .build()
    }

    internal val receiptSyncScheduler by lazy {
        if (BuildConfig.HISTORY_API_URL.isEmpty()) null else ReceiptSyncScheduler(
            WorkManager.getInstance(this),
            receiptDatabase.receiptSyncRunDao(),
            synchronizationScope
        )
    }

    internal val receipts: ReceiptRepository by lazy {
        val baseUrl = BuildConfig.HISTORY_API_URL
        if (baseUrl.isEmpty()) {
            LocalReceiptRepository(this)
        } else {
            val remote = KtorReceiptRemoteDataSource(
                clientProvider = { createHistoryHttpClient(baseUrl, tokenProvider = historyToken::get) },
                logRequest = { message -> if (BuildConfig.DEBUG) Log.d(NETWORK_LOG_TAG, message) }
            )
            OfflineFirstReceiptRepository(
                remote,
                RoomReceiptLocalDataSource(receiptDatabase.receiptDao()),
                onReceiptChanged = { receiptSyncScheduler?.requestSync() }
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        synchronizationScope.launch {
            val scheduler = receiptSyncScheduler ?: return@launch
            val repository = receipts as? OfflineFirstReceiptRepository ?: return@launch
            scheduler.watchPendingChanges(repository::hasPendingSync)
        }
    }

    internal fun updateHistoryToken(token: String) {
        historyToken.set(token)
        synchronizationScope.launch {
            if ((receipts as? OfflineFirstReceiptRepository)?.hasPendingSync() == true) {
                receiptSyncScheduler?.requestSync()
            }
        }
    }
}
