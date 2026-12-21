package com.nordix.chekly.di

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.work.WorkManager
import com.nordix.chekly.BuildConfig
import com.nordix.chekly.data.local.MIGRATION_1_2
import com.nordix.chekly.data.local.MIGRATION_2_3
import com.nordix.chekly.data.local.MIGRATION_3_4
import com.nordix.chekly.data.local.MIGRATION_4_5
import com.nordix.chekly.data.local.MIGRATION_4_7
import com.nordix.chekly.data.local.MIGRATION_5_7
import com.nordix.chekly.data.local.MIGRATION_6_7
import com.nordix.chekly.data.local.ReceiptDatabase
import com.nordix.chekly.data.local.RoomReceiptLocalDataSource
import com.nordix.chekly.data.network.HistorySession
import com.nordix.chekly.data.network.KtorReceiptRemoteDataSource
import com.nordix.chekly.data.network.createHistoryHttpClient
import com.nordix.chekly.data.repository.ReceiptRepository
import com.nordix.chekly.data.repository.impl.LocalReceiptRepository
import com.nordix.chekly.data.repository.impl.OfflineFirstReceiptRepository
import com.nordix.chekly.sync.ReceiptSyncScheduler
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

private const val NETWORK_LOG_TAG = "CheklyNetwork"

@Module
@InstallIn(SingletonComponent::class)
internal object ReceiptDataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): ReceiptDatabase =
        Room.databaseBuilder(
            context,
            ReceiptDatabase::class.java,
            context.noBackupFilesDir.resolve("history_cache.db").absolutePath
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_4_7, MIGRATION_5_7, MIGRATION_6_7)
            .build()

    @Provides
    @Singleton
    fun historyHttpClient(session: HistorySession): HttpClient =
        createHistoryHttpClient(BuildConfig.HISTORY_API_URL, tokenProvider = { session.token })

    @Provides
    @Singleton
    @ApplicationScope
    fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides
    @Singleton
    fun syncScheduler(
        @ApplicationContext context: Context,
        database: ReceiptDatabase,
        @ApplicationScope scope: CoroutineScope
    ): ReceiptSyncScheduler =
        ReceiptSyncScheduler(WorkManager.getInstance(context), database.receiptSyncRunDao(), scope)

    @Provides
    @Singleton
    fun receipts(
        @ApplicationContext context: Context,
        database: Lazy<ReceiptDatabase>,
        client: Lazy<HttpClient>,
        scheduler: Lazy<ReceiptSyncScheduler>
    ): ReceiptRepository {
        if (BuildConfig.HISTORY_API_URL.isEmpty()) return LocalReceiptRepository(context)

        val remote = KtorReceiptRemoteDataSource(
            clientProvider = client::get,
            logRequest = { message -> if (BuildConfig.DEBUG) Log.d(NETWORK_LOG_TAG, message) }
        )
        return OfflineFirstReceiptRepository(
            remote,
            RoomReceiptLocalDataSource(database.get().receiptDao()),
            onReceiptChanged = { scheduler.get().requestSync() }
        )
    }
}
