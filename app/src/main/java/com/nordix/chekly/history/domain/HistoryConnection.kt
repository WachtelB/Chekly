package com.nordix.chekly.history.domain

import kotlinx.coroutines.flow.Flow

internal interface HistoryConnection {
    val hasRemote: Boolean
    val online: Flow<Boolean>

    fun updateToken(token: String)
}
