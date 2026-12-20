package com.nordix.chekly.di

import android.content.Context
import com.nordix.chekly.data.local.prefs.DataStoreHistorySettingsRepository
import com.nordix.chekly.data.network.HistorySession
import com.nordix.chekly.data.repository.BudgetLimitsRepository
import com.nordix.chekly.data.repository.HistorySettingsRepository
import com.nordix.chekly.data.repository.PeriodRepository
import com.nordix.chekly.data.repository.ReceiptPhotoRepository
import com.nordix.chekly.data.repository.impl.FileReceiptPhotoRepository
import com.nordix.chekly.data.repository.impl.InMemoryPeriodRepository
import com.nordix.chekly.data.repository.impl.LocalBudgetLimitsRepository
import com.nordix.chekly.history.domain.HistoryBackgroundSync
import com.nordix.chekly.history.domain.HistoryConnection
import com.nordix.chekly.sync.ReceiptSyncScheduler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class HistoryModule {
    @Binds
    abstract fun historyConnection(session: HistorySession): HistoryConnection

    @Binds
    abstract fun historyBackgroundSync(scheduler: ReceiptSyncScheduler): HistoryBackgroundSync

    companion object {
        @Provides
        @Singleton
        fun periods(): PeriodRepository = InMemoryPeriodRepository()

        @Provides
        @Singleton
        fun budgetLimits(@ApplicationContext context: Context): BudgetLimitsRepository =
            LocalBudgetLimitsRepository(context)

        @Provides
        @Singleton
        fun historySettings(@ApplicationContext context: Context): HistorySettingsRepository =
            DataStoreHistorySettingsRepository(context)

        @Provides
        @Singleton
        fun receiptPhotos(@ApplicationContext context: Context): ReceiptPhotoRepository =
            FileReceiptPhotoRepository(context)
    }
}
