package com.nordix.chekly.data

import android.content.Context
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException

private const val PREFERENCES_NAME = "local_receipts"
private const val KEY_RECEIPTS = "entries"

internal class LocalReceiptStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): List<Receipt> {
        val saved = preferences.getString(KEY_RECEIPTS, null) ?: return emptyList()
        return try {
            Json.decodeFromString<List<Receipt>>(saved)
        } catch (_: SerializationException) {
            emptyList()
        }
    }

    fun save(receipts: List<Receipt>) {
        if (!preferences.edit().putString(KEY_RECEIPTS, Json.encodeToString(receipts)).commit()) {
            throw IOException()
        }
    }
}
