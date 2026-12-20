package com.computerworld.app.sync

import android.util.Log
import com.computerworld.app.core.Config
import com.computerworld.app.core.FetchResult
import com.computerworld.app.core.RemoteFetcher
import com.computerworld.app.data.local.ItemStore
import com.computerworld.app.license.LicenseRepository
import com.computerworld.app.license.LicenseState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads the price list from Google Drive and applies it atomically.
 * Rules: only download items when meta.data_version increased; validate everything first;
 * apply in one database transaction; never crash on bad data.
 */
@Singleton
class SyncRepository @Inject constructor(
    private val fetcher: RemoteFetcher,
    private val itemStore: ItemStore,
    private val stateStore: SyncStateStore,
    private val license: LicenseRepository
) {
    private val mutex = Mutex()
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    /**
     * @param checkLicense when true the license key is checked first and a blocked license stops the sync.
     */
    suspend fun sync(checkLicense: Boolean = true): SyncOutcome {
        if (!mutex.tryLock()) return SyncOutcome.Busy
        _isSyncing.value = true
        try {
            return doSync(checkLicense)
        } finally {
            _isSyncing.value = false
            mutex.unlock()
        }
    }

    private suspend fun doSync(checkLicense: Boolean): SyncOutcome {
        if (checkLicense && license.refresh() is LicenseState.Blocked) {
            return SyncOutcome.Failed(SyncErrorKind.LICENSE_BLOCKED)
        }
        val useScript = Config.scriptReady()
        val csvReady = Config.isConfigured(Config.META_CSV_URL) && Config.isConfigured(Config.ITEMS_CSV_URL)
        if (!useScript && !csvReady) {
            return fail(SyncErrorKind.NOT_CONFIGURED)
        }
        val metaUrl = if (useScript) Config.scriptReadUrl("meta") else Config.META_CSV_URL
        val itemsUrl = if (useScript) Config.scriptReadUrl("items") else Config.ITEMS_CSV_URL
        return try {
            val metaResponse = fetcher.fetch(metaUrl)
            requireCsv(metaResponse)
            val meta = MetaCsvParser.parse(metaResponse.body)

            val localVersion = stateStore.info.first().dataVersion
            if (meta.dataVersion <= localVersion) {
                stateStore.markChecked(System.currentTimeMillis())
                return SyncOutcome.UpToDate(localVersion)
            }

            val itemsResponse = fetcher.fetch(itemsUrl)
            requireCsv(itemsResponse)
            val items = when (val result = ItemsCsvImporter.parse(itemsResponse.body)) {
                is ImportResult.Success -> result.items
                is ImportResult.Failure ->
                    throw DataException(result.errors.take(5).joinToString("\n"))
            }

            // Safety net against a truncated or wrong sheet wiping the shop's prices.
            val existing = itemStore.count()
            if (existing >= 10 && items.size < existing / 2) {
                throw DataException(
                    "The new list has only ${items.size} items but the app has $existing. " +
                        "Items must be set inactive (active=0), not deleted."
                )
            }

            itemStore.replaceAll(items)
            stateStore.saveSuccess(meta, System.currentTimeMillis())
            SyncOutcome.Updated(meta.dataVersion, items.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DataException) {
            fail(SyncErrorKind.INVALID_DATA, e.message.orEmpty())
        } catch (e: HttpStatusException) {
            fail(SyncErrorKind.SERVER, e.code.toString())
        } catch (e: IOException) {
            Log.w(TAG, "Sync network error", e)
            fail(SyncErrorKind.NETWORK)
        } catch (e: Exception) {
            Log.e(TAG, "Sync failed", e)
            fail(SyncErrorKind.INVALID_DATA, e.message.orEmpty())
        }
    }

    private fun requireCsv(response: FetchResult) {
        if (!response.isSuccess) throw HttpStatusException(response.code)
        if (response.body.trimStart().startsWith("#ERROR")) {
            throw DataException(response.body.trim().take(200))
        }
        if (response.looksLikeHtml) {
            throw DataException(
                "The link did not return a CSV file. Check that the sheet tab is published to the web as CSV."
            )
        }
    }

    private suspend fun fail(kind: SyncErrorKind, detail: String = ""): SyncOutcome {
        stateStore.saveError(kind, detail)
        return SyncOutcome.Failed(kind, detail)
    }

    private companion object {
        const val TAG = "SyncRepository"
    }
}
