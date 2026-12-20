package com.computerworld.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Kept in its own table so price sync never wipes a user's favorites. */
@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val itemId: Int
)
