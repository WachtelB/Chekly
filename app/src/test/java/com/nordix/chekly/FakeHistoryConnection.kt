package com.nordix.chekly

import com.nordix.chekly.history.domain.HistoryConnection
import kotlinx.coroutines.flow.flowOf

internal object FakeHistoryConnection : HistoryConnection {
    override val hasRemote = false
    override val online = flowOf(true)

    override fun updateToken(token: String) = Unit
}
