package com.computerworld.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Only salted bcrypt hashes are stored, never the password or PIN itself. */
@Entity(tableName = "users", indices = [Index(value = ["username"], unique = true)])
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    val displayName: String,
    val role: String,
    val passwordHash: String,
    /** Empty until the user sets a PIN after the first password login. */
    val pinHash: String,
    val active: Boolean,
    val failedAttempts: Int,
    /** Epoch ms until which login is blocked, 0 = not locked. */
    val lockedUntil: Long,
    val createdAt: Long
)
