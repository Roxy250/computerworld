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
        AuditEntity::class,
        BillEntity::class,
        BillLineEntity::class,
        BillCounterEntity::class,
        CustomerEntity::class,
        LedgerPaymentEntity::class,
        ApplicationEntity::class,
        StockMovementEntity::class,
        SupplierEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun userDao(): UserDao
    abstract fun permissionDao(): PermissionDao
    abstract fun auditDao(): AuditDao
    abstract fun billDao(): BillDao
    abstract fun customerDao(): CustomerDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun applicationDao(): ApplicationDao
    abstract fun stockDao(): StockDao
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

/** v2 -> v3: bills, bill lines and bill number counters. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS bills (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "billNumber TEXT NOT NULL, " +
                "createdAt INTEGER NOT NULL, " +
                "userId INTEGER NOT NULL, " +
                "userName TEXT NOT NULL, " +
                "customerName TEXT NOT NULL, " +
                "customerPhone TEXT NOT NULL, " +
                "subtotalPaise INTEGER NOT NULL, " +
                "discountPaise INTEGER NOT NULL, " +
                "totalPaise INTEGER NOT NULL, " +
                "paidCashPaise INTEGER NOT NULL, " +
                "paidUpiPaise INTEGER NOT NULL, " +
                "duePaise INTEGER NOT NULL, " +
                "status TEXT NOT NULL, " +
                "cancelReason TEXT NOT NULL, " +
                "cancelledAt INTEGER NOT NULL, " +
                "cancelledBy TEXT NOT NULL)"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_bills_billNumber ON bills (billNumber)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_bills_createdAt ON bills (createdAt)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS bill_lines (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "billId INTEGER NOT NULL, " +
                "itemId INTEGER NOT NULL, " +
                "itemType TEXT NOT NULL, " +
                "category TEXT NOT NULL, " +
                "name TEXT NOT NULL, " +
                "details TEXT NOT NULL, " +
                "qty INTEGER NOT NULL, " +
                "unitPaise INTEGER NOT NULL, " +
                "listPaise INTEGER NOT NULL, " +
                "lineTotalPaise INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_bill_lines_billId ON bill_lines (billId)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS bill_counters (" +
                "counterKey TEXT PRIMARY KEY NOT NULL, " +
                "lastNumber INTEGER NOT NULL)"
        )
    }
}

/** v3 -> v4: customers, credit ledger payments, application tracker; bills get a customer link. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS customers (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL, " +
                "phone TEXT NOT NULL, " +
                "createdAt INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_customers_phone ON customers (phone)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS ledger_payments (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "customerId INTEGER NOT NULL, " +
                "amountPaise INTEGER NOT NULL, " +
                "mode TEXT NOT NULL, " +
                "createdAt INTEGER NOT NULL, " +
                "userId INTEGER NOT NULL, " +
                "userName TEXT NOT NULL, " +
                "voided INTEGER NOT NULL, " +
                "voidReason TEXT NOT NULL, " +
                "voidedBy TEXT NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_ledger_payments_customerId ON ledger_payments (customerId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_ledger_payments_createdAt ON ledger_payments (createdAt)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS applications (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "serviceName TEXT NOT NULL, " +
                "refNo TEXT NOT NULL, " +
                "status TEXT NOT NULL, " +
                "expectedAt INTEGER NOT NULL, " +
                "customerId INTEGER NOT NULL, " +
                "customerName TEXT NOT NULL, " +
                "customerPhone TEXT NOT NULL, " +
                "billId INTEGER NOT NULL, " +
                "createdAt INTEGER NOT NULL, " +
                "updatedAt INTEGER NOT NULL, " +
                "createdBy TEXT NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_applications_status ON applications (status)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_applications_customerId ON applications (customerId)")

        // Link old bills to customers (created from the names and phones already on those bills).
        db.execSQL("ALTER TABLE bills ADD COLUMN customerId INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "INSERT INTO customers (name, phone, createdAt) " +
                "SELECT customerName, customerPhone, MIN(createdAt) FROM bills " +
                "WHERE customerName != '' OR customerPhone != '' GROUP BY customerName, customerPhone"
        )
        db.execSQL(
            "UPDATE bills SET customerId = COALESCE((SELECT c.id FROM customers c " +
                "WHERE c.name = bills.customerName AND c.phone = bills.customerPhone LIMIT 1), 0)"
        )
    }
}

/** v4 -> v5: stock movements, suppliers; bill lines remember the cost price (for profit). */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS stock_movements (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "itemId INTEGER NOT NULL, " +
                "delta INTEGER NOT NULL, " +
                "kind TEXT NOT NULL, " +
                "billId INTEGER NOT NULL, " +
                "supplierId INTEGER NOT NULL, " +
                "unitCostPaise INTEGER NOT NULL, " +
                "note TEXT NOT NULL, " +
                "userName TEXT NOT NULL, " +
                "createdAt INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_movements_itemId ON stock_movements (itemId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_movements_billId ON stock_movements (billId)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS suppliers (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL, " +
                "phone TEXT NOT NULL)"
        )
        db.execSQL("ALTER TABLE bill_lines ADD COLUMN costPaise INTEGER NOT NULL DEFAULT 0")
    }
}
