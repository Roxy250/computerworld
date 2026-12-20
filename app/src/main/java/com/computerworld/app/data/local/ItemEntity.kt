package com.computerworld.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

object ItemTypes {
    const val SERVICE = "service"
    const val SALE = "sale"
}

/**
 * One row of the master list. IDs are permanent (bills will refer to them).
 * Money is stored in paise (Long) to avoid floating point errors.
 */
@Entity(tableName = "items")
data class ItemEntity(
    @PrimaryKey val id: Int,
    val type: String,
    val category: String,
    val name: String,
    val details: String,
    val pricePaise: Long,
    val priceNote: String,
    val costPaise: Long,
    val stock: Int,
    val active: Boolean,
    @ColumnInfo(defaultValue = "''") val barcode: String = ""
)
