package com.nordix.chekly.data.local.prefs

import android.content.Context
import com.nordix.chekly.data.model.Receipt
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val PREFERENCES_NAME = "local_receipts"
private const val KEY_RECEIPTS = "entries"

internal class PrefsReceiptStorage(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val appContext = context.applicationContext
    private val preferences by lazy { appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE) }

    suspend fun load(): List<Receipt> = withContext(ioDispatcher) {
        val saved = preferences.getString(KEY_RECEIPTS, null) ?: return@withContext emptyList()
        try {
            Json.decodeFromString<List<Receipt>>(saved)
        } catch (_: SerializationException) {
            emptyList()
        }
    }

    suspend fun save(receipts: List<Receipt>) = withContext(ioDispatcher) {
        if (!preferences.edit().putString(KEY_RECEIPTS, Json.encodeToString(receipts)).commit()) {
            throw IOException()
        }
    }
}
