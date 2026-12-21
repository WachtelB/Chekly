package com.nordix.chekly.data.network

import android.content.Context
import com.nordix.chekly.BuildConfig
import com.nordix.chekly.data.repository.ReceiptRepository
import com.nordix.chekly.data.repository.impl.OfflineFirstReceiptRepository
import com.nordix.chekly.di.ApplicationScope
import com.nordix.chekly.history.domain.HistoryConnection
import com.nordix.chekly.sync.ReceiptSyncScheduler
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private const val HISTORY_TOKEN = "chekly-demo"

@Singleton
internal class HistorySession @Inject constructor(
    @ApplicationContext context: Context,
    private val receipts: Lazy<ReceiptRepository>,
    private val scheduler: Lazy<ReceiptSyncScheduler>,
    @ApplicationScope private val scope: CoroutineScope
) : HistoryConnection {
    private val currentToken = AtomicReference(HISTORY_TOKEN)

    override val hasRemote = BuildConfig.HISTORY_API_URL.isNotEmpty()
    override val online = if (hasRemote) context.observeHistoryConnection() else flowOf(true)
    val token: String get() = currentToken.get()

    fun watchPendingChanges() {
        if (!hasRemote) return
        scope.launch {
            val repository = receipts.get() as? OfflineFirstReceiptRepository ?: return@launch
            scheduler.get().watchPendingChanges(repository::hasPendingSync)
        }
    }

    override fun updateToken(token: String) {
        currentToken.set(token)
        if (!hasRemote) return
        scope.launch {
            val repository = receipts.get() as? OfflineFirstReceiptRepository ?: return@launch
            if (repository.hasPendingSync()) scheduler.get().requestSync()
        }
    }
}
