package com.computerworld.app.auth

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.appSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "app_settings")

@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val autoLockKey = intPreferencesKey("auto_lock_minutes")

    /** Minutes of no activity before the user is logged out. 0 = never. */
    val autoLockMinutes: Flow<Int> = context.appSettingsStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[autoLockKey] ?: DEFAULT_AUTO_LOCK_MINUTES }

    suspend fun setAutoLockMinutes(minutes: Int) {
        context.appSettingsStore.edit { it[autoLockKey] = minutes }
    }

    companion object {
        const val DEFAULT_AUTO_LOCK_MINUTES = 5
    }
}
