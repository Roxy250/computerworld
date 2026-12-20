package com.computerworld.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemDao {

    @Query("SELECT * FROM items WHERE active = 1 ORDER BY id")
    fun observeActive(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun byId(id: Int): ItemEntity?

    @Query("SELECT * FROM items WHERE barcode = :code AND barcode != '' LIMIT 1")
    suspend fun findByBarcode(code: String): ItemEntity?

    @Query("SELECT COUNT(*) FROM items")
    suspend fun count(): Int

    @Query("SELECT id FROM items")
    suspend fun allIds(): List<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ItemEntity>)

    @Query("UPDATE items SET active = 0 WHERE id IN (:ids)")
    suspend fun deactivate(ids: List<Int>)

    @Query("UPDATE items SET pricePaise = :paise WHERE id = :id")
    suspend fun updatePrice(id: Int, paise: Long)

    @Query("UPDATE items SET barcode = :code WHERE id = :id")
    suspend fun updateBarcode(id: Int, code: String)
}
