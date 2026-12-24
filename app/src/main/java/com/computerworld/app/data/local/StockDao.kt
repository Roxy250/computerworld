package com.computerworld.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StockDao {

    @Insert
    suspend fun insertMovement(movement: StockMovementEntity): Long

    @Insert
    suspend fun insertMovements(movements: List<StockMovementEntity>)

    @Query("SELECT itemId, SUM(delta) AS delta FROM stock_movements GROUP BY itemId")
    fun observeSums(): Flow<List<StockSum>>

    @Query("SELECT COALESCE(SUM(delta), 0) FROM stock_movements WHERE itemId = :itemId")
    suspend fun deltaFor(itemId: Int): Int

    @Query("SELECT * FROM stock_movements WHERE itemId = :itemId ORDER BY createdAt DESC, id DESC LIMIT 30")
    fun observeHistory(itemId: Int): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements WHERE billId = :billId AND kind = 'SALE'")
    suspend fun salesForBill(billId: Long): List<StockMovementEntity>

    @Query("SELECT * FROM suppliers ORDER BY name COLLATE NOCASE")
    fun observeSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun supplierByName(name: String): SupplierEntity?

    @Insert
    suspend fun insertSupplier(supplier: SupplierEntity): Long

    @Query("DELETE FROM suppliers WHERE id = :id")
    suspend fun deleteSupplier(id: Long)
}
