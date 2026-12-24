package com.computerworld.app.data.local

import androidx.room.withTransaction
import javax.inject.Inject
import javax.inject.Singleton

/** All writes to the items table go through here, always inside one transaction. */
@Singleton
class ItemStore @Inject constructor(
    private val db: AppDatabase,
    private val dao: ItemDao
) {
    suspend fun count(): Int = dao.count()

    /** Inserts the seed data only if the table is still empty (checked inside the transaction). */
    suspend fun insertIfEmpty(items: List<ItemEntity>): Boolean = db.withTransaction {
        if (dao.count() > 0) {
            false
        } else {
            dao.upsertAll(items)
            true
        }
    }

    /**
     * Atomic swap: either the whole new list is applied or nothing changes.
     * Items missing from the new list are NOT deleted (bills refer to IDs); they are set inactive.
     */
    suspend fun replaceAll(items: List<ItemEntity>) {
        db.withTransaction {
            val incomingIds = items.mapTo(HashSet()) { it.id }
            val missing = dao.allIds().filter { it !in incomingIds }
            dao.upsertAll(items)
            missing.chunked(500).forEach { dao.deactivate(it) }
        }
    }

    suspend fun upsert(item: ItemEntity) = dao.upsertAll(listOf(item))

    suspend fun setPrice(id: Int, paise: Long) = dao.updatePrice(id, paise)

    suspend fun setBarcode(id: Int, code: String) = dao.updateBarcode(id, code)
}
