package com.computerworld.app.data.local

import androidx.room.Entity

/** Permission flags per role, editable by Admin without an app update. */
@Entity(tableName = "role_permissions", primaryKeys = ["role", "permission"])
data class RolePermissionEntity(
    val role: String,
    val permission: String,
    val allowed: Boolean
)
