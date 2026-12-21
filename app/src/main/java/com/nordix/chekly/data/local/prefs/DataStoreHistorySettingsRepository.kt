package com.nordix.chekly.data.local.prefs

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.nordix.chekly.data.model.search.ReceiptSortOrder
import com.nordix.chekly.data.repository.HistorySettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private const val SETTINGS_NAME = "history_settings"
private val SORT_ORDER = stringPreferencesKey("sort_order")

internal class DataStoreHistorySettingsRepository @Inject constructor(
    @ApplicationContext context: Context
) : HistorySettingsRepository {
    private val dataStore = PreferenceDataStoreFactory.create {
        context.applicationContext.preferencesDataStoreFile(SETTINGS_NAME)
    }

    override val sortOrder = dataStore.data.catch { error ->
        if (error !is IOException) throw error
        emit(emptyPreferences())
    }.map { preferences ->
        ReceiptSortOrder.entries.find { it.name == preferences[SORT_ORDER] } ?: ReceiptSortOrder.BY_DATE_DESC
    }

    override suspend fun saveSortOrder(sortOrder: ReceiptSortOrder) {
        dataStore.edit { it[SORT_ORDER] = sortOrder.name }
    }
}
