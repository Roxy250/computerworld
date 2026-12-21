package com.computerworld.app.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A customer: name and phone only (no Aadhaar numbers or documents are ever stored). */
@Entity(tableName = "customers", indices = [Index(value = ["phone"])])
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val createdAt: Long
)

object PayModes {
    const val CASH = "CASH"
    const val UPI = "UPI"
}

/** Money received from a customer against what they owe (credit ledger). */
@Entity(
    tableName = "ledger_payments",
    indices = [Index(value = ["customerId"]), Index(value = ["createdAt"])]
)
data class LedgerPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val amountPaise: Long,
    val mode: String,
    val createdAt: Long,
    val userId: Long,
    val userName: String,
    val voided: Boolean,
    val voidReason: String,
    val voidedBy: String
)

/** A customer together with what they owe: billedDue (unpaid parts of active bills) minus paid (ledger receipts). */
data class CustomerRow(
    @Embedded val customer: CustomerEntity,
    val billedDue: Long,
    val paid: Long
) {
    val balancePaise: Long get() = billedDue - paid
}

object AppStatuses {
    const val APPLIED = "APPLIED"
    const val PROCESSING = "PROCESSING"
    const val READY = "READY"
    const val DELIVERED = "DELIVERED"
    const val REJECTED = "REJECTED"
    val ALL = listOf(APPLIED, PROCESSING, READY, DELIVERED, REJECTED)
}

/** One application being tracked for a customer (acknowledgment / ARN number and status). */
@Entity(
    tableName = "applications",
    indices = [Index(value = ["status"]), Index(value = ["customerId"])]
)
data class ApplicationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val serviceName: String,
    val refNo: String,
    val status: String,
    /** Expected ready date (local midnight millis), 0 = not set. */
    val expectedAt: Long,
    val customerId: Long,
    val customerName: String,
    val customerPhone: String,
    val billId: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val createdBy: String
)
