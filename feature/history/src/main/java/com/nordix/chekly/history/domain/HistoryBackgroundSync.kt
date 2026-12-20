package com.nordix.chekly.history.domain

import kotlinx.coroutines.flow.Flow

interface HistoryBackgroundSync {
    val state: Flow<HistoryBackgroundSyncState?>

    fun requestSync()

    fun cancelSync()
}
