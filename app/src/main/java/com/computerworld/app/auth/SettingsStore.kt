package com.computerworld.app.auth

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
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

    private val priceLimitKey = intPreferencesKey("price_adjust_limit_rupees")
    private val seriesKey = stringPreferencesKey("bill_series")

    /** How many rupees a Staff user may change a line price by without a Manager PIN. */
    val priceAdjustLimitRupees: Flow<Int> = context.appSettingsStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[priceLimitKey] ?: DEFAULT_PRICE_LIMIT_RUPEES }

    /** Letters at the start of every bill number of this phone (keeps phones from clashing). */
    val billSeries: Flow<String> = context.appSettingsStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[seriesKey] ?: DEFAULT_BILL_SERIES }

    private val lowStockKey = intPreferencesKey("low_stock_limit")

    /** A product is "low" when its stock on hand is at or below this number. */
    val lowStockLimit: Flow<Int> = context.appSettingsStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[lowStockKey] ?: DEFAULT_LOW_STOCK }

    suspend fun setLowStockLimit(limit: Int) {
        context.appSettingsStore.edit { it[lowStockKey] = limit }
    }

    suspend fun setPriceAdjustLimitRupees(rupees: Int) {
        context.appSettingsStore.edit { it[priceLimitKey] = rupees }
    }

    suspend fun setBillSeries(series: String) {
        context.appSettingsStore.edit { it[seriesKey] = series }
    }

    suspend fun setAutoLockMinutes(minutes: Int) {
        context.appSettingsStore.edit { it[autoLockKey] = minutes }
    }

    companion object {
        const val DEFAULT_AUTO_LOCK_MINUTES = 5
        const val DEFAULT_PRICE_LIMIT_RUPEES = 10
        const val DEFAULT_BILL_SERIES = "A"
        const val DEFAULT_LOW_STOCK = 5
    }
}
