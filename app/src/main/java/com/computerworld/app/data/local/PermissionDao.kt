package com.computerworld.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PermissionDao {

    @Query("SELECT * FROM role_permissions")
    fun observeAll(): Flow<List<RolePermissionEntity>>

    @Query("SELECT allowed FROM role_permissions WHERE role = :role AND permission = :permission")
    suspend fun isAllowed(role: String, permission: String): Boolean?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(rows: List<RolePermissionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: RolePermissionEntity)
}
