package com.nordix.chekly.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nordix.chekly.data.ReceiptSortOrder
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.historyDataStore by preferencesDataStore(name = "history_settings")
private val SORT_ORDER = stringPreferencesKey("sort_order")

class HistoryPreferences(context: Context) {
    private val dataStore = context.applicationContext.historyDataStore

    val sortOrder = dataStore.data.catch { error ->
        if (error !is IOException) throw error
        emit(emptyPreferences())
    }.map { preferences ->
        ReceiptSortOrder.entries.find { it.name == preferences[SORT_ORDER] } ?: ReceiptSortOrder.BY_DATE_DESC
    }

    suspend fun saveSortOrder(sortOrder: ReceiptSortOrder) {
        dataStore.edit { it[SORT_ORDER] = sortOrder.name }
    }
}
