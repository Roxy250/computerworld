package com.computerworld.app.sync

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.syncDataStore: DataStore<Preferences> by preferencesDataStore(name = "sync_state")

data class SyncInfo(
    val dataVersion: Int = 0,
    val updatedOn: String = "",
    val shopName: String = "",
    val shopPhone: String = "",
    val lastSyncMillis: Long = 0L,
    val lastErrorKind: String = "",
    val lastErrorDetail: String = ""
)

@Singleton
class SyncStateStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val VERSION = intPreferencesKey("data_version")
        val UPDATED_ON = stringPreferencesKey("updated_on")
        val SHOP_NAME = stringPreferencesKey("shop_name")
        val SHOP_PHONE = stringPreferencesKey("shop_phone")
        val LAST_SYNC = longPreferencesKey("last_sync_millis")
        val ERROR_KIND = stringPreferencesKey("last_error_kind")
        val ERROR_DETAIL = stringPreferencesKey("last_error_detail")
    }

    val info: Flow<SyncInfo> = context.syncDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { p ->
            SyncInfo(
                dataVersion = p[Keys.VERSION] ?: 0,
                updatedOn = p[Keys.UPDATED_ON] ?: "",
                shopName = p[Keys.SHOP_NAME] ?: "",
                shopPhone = p[Keys.SHOP_PHONE] ?: "",
                lastSyncMillis = p[Keys.LAST_SYNC] ?: 0L,
                lastErrorKind = p[Keys.ERROR_KIND] ?: "",
                lastErrorDetail = p[Keys.ERROR_DETAIL] ?: ""
            )
        }

    suspend fun saveSuccess(meta: RemoteMeta, nowMillis: Long) {
        context.syncDataStore.edit { p ->
            p[Keys.VERSION] = meta.dataVersion
            p[Keys.UPDATED_ON] = meta.updatedOn
            p[Keys.SHOP_NAME] = meta.shopName
            p[Keys.SHOP_PHONE] = meta.shopPhone
            p[Keys.LAST_SYNC] = nowMillis
            p.remove(Keys.ERROR_KIND)
            p.remove(Keys.ERROR_DETAIL)
        }
    }

    /** Server reachable and data already current. */
    suspend fun markChecked(nowMillis: Long) {
        context.syncDataStore.edit { p ->
            p[Keys.LAST_SYNC] = nowMillis
            p.remove(Keys.ERROR_KIND)
            p.remove(Keys.ERROR_DETAIL)
        }
    }

    suspend fun saveError(kind: SyncErrorKind, detail: String) {
        context.syncDataStore.edit { p ->
            p[Keys.ERROR_KIND] = kind.name
            p[Keys.ERROR_DETAIL] = detail
        }
    }
}
