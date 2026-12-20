package com.computerworld.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ItemEntity::class,
        UserEntity::class,
        RolePermissionEntity::class,
        AuditEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun userDao(): UserDao
    abstract fun permissionDao(): PermissionDao
    abstract fun auditDao(): AuditDao
}

/** v1 -> v2: barcode column, users, permissions, audit log; favorites removed. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE items ADD COLUMN barcode TEXT NOT NULL DEFAULT ''")
        db.execSQL("DROP TABLE IF EXISTS favorites")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS users (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "username TEXT NOT NULL, " +
                "displayName TEXT NOT NULL, " +
                "role TEXT NOT NULL, " +
                "passwordHash TEXT NOT NULL, " +
                "pinHash TEXT NOT NULL, " +
                "active INTEGER NOT NULL, " +
                "failedAttempts INTEGER NOT NULL, " +
                "lockedUntil INTEGER NOT NULL, " +
                "createdAt INTEGER NOT NULL)"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_users_username ON users (username)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS role_permissions (" +
                "role TEXT NOT NULL, " +
                "permission TEXT NOT NULL, " +
                "allowed INTEGER NOT NULL, " +
                "PRIMARY KEY(role, permission))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS audit_log (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "timestamp INTEGER NOT NULL, " +
                "actor TEXT NOT NULL, " +
                "action TEXT NOT NULL, " +
                "details TEXT NOT NULL)"
        )
    }
}
