package com.nordix.chekly.history.domain

import kotlinx.coroutines.flow.Flow

internal interface HistoryBackgroundSync {
    val state: Flow<HistoryBackgroundSyncState?>

    fun requestSync()

    fun cancelSync()
}
