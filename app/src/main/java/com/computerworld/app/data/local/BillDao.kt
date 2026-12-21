package com.computerworld.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BillDao {

    @Insert
    suspend fun insertBill(bill: BillEntity): Long

    @Insert
    suspend fun insertLines(lines: List<BillLineEntity>)

    /** userId = -1 means all users. */
    @Query(
        "SELECT * FROM bills WHERE createdAt >= :start AND createdAt < :end " +
            "AND (:userId < 0 OR userId = :userId) ORDER BY createdAt DESC"
    )
    fun observeBetween(start: Long, end: Long, userId: Long): Flow<List<BillEntity>>

    @Query(
        "SELECT l.* FROM bill_lines l INNER JOIN bills b ON b.id = l.billId " +
            "WHERE b.createdAt >= :start AND b.createdAt < :end AND b.status = 'ACTIVE' " +
            "AND (:userId < 0 OR b.userId = :userId)"
    )
    fun observeLinesBetween(start: Long, end: Long, userId: Long): Flow<List<BillLineEntity>>

    @Query("SELECT * FROM bills WHERE customerId = :customerId ORDER BY createdAt DESC")
    fun observeForCustomer(customerId: Long): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills WHERE id = :id")
    suspend fun billById(id: Long): BillEntity?

    @Query("SELECT * FROM bill_lines WHERE billId = :billId ORDER BY id")
    suspend fun linesFor(billId: Long): List<BillLineEntity>

    @Query(
        "UPDATE bills SET status = 'CANCELLED', cancelReason = :reason, cancelledAt = :at, " +
            "cancelledBy = :by WHERE id = :id AND status = 'ACTIVE'"
    )
    suspend fun cancel(id: Long, reason: String, at: Long, by: String): Int

    @Query("SELECT lastNumber FROM bill_counters WHERE counterKey = :key")
    suspend fun lastNumber(key: String): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCounter(counter: BillCounterEntity)
}
