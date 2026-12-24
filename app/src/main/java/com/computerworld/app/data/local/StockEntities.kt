package com.computerworld.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object StockKinds {
    const val PURCHASE = "PURCHASE"
    const val ADJUST = "ADJUST"
    const val SALE = "SALE"
    const val SALE_CANCEL = "SALE_CANCEL"
}

/**
 * One change of a product's stock on this phone. Stock on hand =
 * the sheet's "stock" column (the opening count) + the sum of all movements.
 */
@Entity(
    tableName = "stock_movements",
    indices = [Index(value = ["itemId"]), Index(value = ["billId"])]
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Int,
    /** Positive adds stock, negative removes it. */
    val delta: Int,
    val kind: String,
    /** The bill that caused a SALE or SALE_CANCEL (0 otherwise). */
    val billId: Long,
    /** Supplier of a PURCHASE (0 = none). */
    val supplierId: Long,
    /** Cost per unit of a PURCHASE in paise (0 = not entered). */
    val unitCostPaise: Long,
    val note: String,
    val userName: String,
    val createdAt: Long
)

@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String
)

/** Result row of the "sum per item" query. */
data class StockSum(val itemId: Int, val delta: Int)
