package com.nordix.chekly.data.network

import android.util.Log
import com.nordix.chekly.BuildConfig
import com.nordix.chekly.data.Receipt
import com.nordix.chekly.data.ReceiptDataSource
import com.nordix.chekly.data.ReceiptRepository
import com.nordix.chekly.data.ReceiptSortOrder
import com.nordix.chekly.data.SelectedPeriod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference

private const val NETWORK_LOG_TAG = "CheklyNetwork"
private const val DEMO_TOKEN = "chekly-demo"

internal data object NetworkReceiptRepository : ReceiptDataSource {
    private val token = AtomicReference(DEMO_TOKEN)
    private val api by lazy {
        ReceiptApi(
            client = createHistoryHttpClient(BuildConfig.HISTORY_API_URL, tokenProvider = token::get),
            onReceiptSaved = ReceiptRepository::publishSavedReceipt,
            logRequest = { message ->
                if (BuildConfig.DEBUG) Log.d(NETWORK_LOG_TAG, message)
            }
        )
    }

    override suspend fun searchReceipts(
        period: SelectedPeriod,
        query: String,
        category: String?,
        sortOrder: ReceiptSortOrder,
        cursor: String?
    ) = withContext(Dispatchers.IO) { api.searchReceipts(period, query, category, sortOrder, cursor) }

    override suspend fun loadReceipt(id: String) =
        withContext(Dispatchers.IO) { api.loadReceipt(id) }

    override suspend fun saveReceipt(receipt: Receipt) =
        withContext(Dispatchers.IO) { api.saveReceipt(receipt) }

    override suspend fun createReceipt(receipt: Receipt) =
        withContext(Dispatchers.IO) { api.createReceipt(receipt) }

    fun updateToken(value: String) {
        token.set(value)
    }
}
