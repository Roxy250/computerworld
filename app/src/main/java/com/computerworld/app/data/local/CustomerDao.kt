package com.computerworld.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

private const val CUSTOMER_ROW_SQL =
    "SELECT c.*, " +
        "COALESCE((SELECT SUM(b.duePaise) FROM bills b WHERE b.customerId = c.id AND b.status = 'ACTIVE'), 0) AS billedDue, " +
        "COALESCE((SELECT SUM(p.amountPaise) FROM ledger_payments p WHERE p.customerId = c.id AND p.voided = 0), 0) AS paid " +
        "FROM customers c "

@Dao
interface CustomerDao {

    @Insert
    suspend fun insert(customer: CustomerEntity): Long

    @Update
    suspend fun update(customer: CustomerEntity)

    @Query("SELECT * FROM customers WHERE id = :id")
    suspend fun byId(id: Long): CustomerEntity?

    @Query("SELECT * FROM customers WHERE phone = :phone LIMIT 1")
    suspend fun byPhone(phone: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE phone = '' AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun byNameNoPhone(name: String): CustomerEntity?

    @Query(CUSTOMER_ROW_SQL + "ORDER BY c.name COLLATE NOCASE")
    fun observeRows(): Flow<List<CustomerRow>>

    @Query(CUSTOMER_ROW_SQL + "WHERE c.id = :id")
    fun observeRow(id: Long): Flow<CustomerRow?>
}

@Dao
interface LedgerDao {

    @Insert
    suspend fun insert(payment: LedgerPaymentEntity): Long

    @Query("SELECT * FROM ledger_payments WHERE customerId = :customerId ORDER BY createdAt DESC")
    fun observeFor(customerId: Long): Flow<List<LedgerPaymentEntity>>

    @Query("SELECT * FROM ledger_payments WHERE id = :id")
    suspend fun byId(id: Long): LedgerPaymentEntity?

    @Query("UPDATE ledger_payments SET voided = 1, voidReason = :reason, voidedBy = :by WHERE id = :id AND voided = 0")
    suspend fun markVoided(id: Long, reason: String, by: String): Int

    /** userId = -1 means all users. */
    @Query(
        "SELECT * FROM ledger_payments WHERE createdAt >= :start AND createdAt < :end AND voided = 0 " +
            "AND (:userId < 0 OR userId = :userId)"
    )
    fun observeBetween(start: Long, end: Long, userId: Long): Flow<List<LedgerPaymentEntity>>

    @Query("SELECT COALESCE(SUM(duePaise), 0) FROM bills WHERE customerId = :customerId AND status = 'ACTIVE'")
    suspend fun billedDue(customerId: Long): Long

    @Query("SELECT COALESCE(SUM(amountPaise), 0) FROM ledger_payments WHERE customerId = :customerId AND voided = 0")
    suspend fun paidTotal(customerId: Long): Long
}

@Dao
interface ApplicationDao {

    @Insert
    suspend fun insert(app: ApplicationEntity): Long

    @Update
    suspend fun update(app: ApplicationEntity)

    @Query("SELECT * FROM applications WHERE id = :id")
    suspend fun byId(id: Long): ApplicationEntity?

    @Query("SELECT * FROM applications ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ApplicationEntity>>
}
