package com.computerworld.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object BillStatus {
    const val ACTIVE = "ACTIVE"
    const val CANCELLED = "CANCELLED"
}

/** A saved bill. Prices are snapshots: later price changes never alter it. */
@Entity(
    tableName = "bills",
    indices = [Index(value = ["billNumber"], unique = true), Index(value = ["createdAt"])]
)
data class BillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val billNumber: String,
    val createdAt: Long,
    val userId: Long,
    val userName: String,
    val customerName: String,
    val customerPhone: String,
    val subtotalPaise: Long,
    val discountPaise: Long,
    val totalPaise: Long,
    val paidCashPaise: Long,
    val paidUpiPaise: Long,
    val duePaise: Long,
    val status: String,
    val cancelReason: String,
    val cancelledAt: Long,
    val cancelledBy: String,
    /** Link to the customers table (0 = walk-in customer without a name or phone). */
    @ColumnInfo(defaultValue = "0") val customerId: Long = 0
)

@Entity(tableName = "bill_lines", indices = [Index(value = ["billId"])])
data class BillLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val billId: Long,
    /** 0 for a free-form extra charge. */
    val itemId: Int,
    /** service, sale or custom */
    val itemType: String,
    val category: String,
    val name: String,
    val details: String,
    val qty: Int,
    val unitPaise: Long,
    /** Price list price at the time of billing (to see manual changes later). */
    val listPaise: Long,
    val lineTotalPaise: Long,
    /** Cost price per unit at the time of billing (0 = unknown). Used for profit reports. */
    @ColumnInfo(defaultValue = "0") val costPaise: Long = 0
)

/** Last used bill number per series and day, so numbers never repeat. */
@Entity(tableName = "bill_counters")
data class BillCounterEntity(
    @PrimaryKey val counterKey: String,
    val lastNumber: Int
)
