package com.computerworld.app.sync

import android.content.Context
import android.util.Log
import com.computerworld.app.data.local.ItemStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Loads assets/items_seed.csv on first launch so the app works offline immediately. */
@Singleton
class SeedLoader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val itemStore: ItemStore
) {
    suspend fun seedIfEmpty() = withContext(Dispatchers.IO) {
        try {
            if (itemStore.count() > 0) return@withContext
            val text = try {
                context.assets.open(SEED_FILE).bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (e: java.io.IOException) {
                Log.i(TAG, "No seed file, skipping")
                return@withContext
            }
            when (val result = ItemsCsvImporter.parse(text)) {
                is ImportResult.Success -> itemStore.insertIfEmpty(result.items)
                is ImportResult.Failure ->
                    Log.w(TAG, "Seed file invalid: " + result.errors.joinToString("; "))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Seeding failed", e)
        }
    }

    private companion object {
        const val TAG = "SeedLoader"
        const val SEED_FILE = "items_seed.csv"
    }
}
