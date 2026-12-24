package com.computerworld.app.stock

import androidx.room.withTransaction
import com.computerworld.app.auth.AuditLogger
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Permission
import com.computerworld.app.auth.SettingsStore
import com.computerworld.app.core.formatRupees
import com.computerworld.app.data.local.AppDatabase
import com.computerworld.app.data.local.ItemDao
import com.computerworld.app.data.local.ItemEntity
import com.computerworld.app.data.local.ItemTypes
import com.computerworld.app.data.local.StockDao
import com.computerworld.app.data.local.StockKinds
import com.computerworld.app.data.local.StockMovementEntity
import com.computerworld.app.data.local.SupplierEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

enum class StockError {
    NOT_ALLOWED,
    ITEM_NOT_FOUND,
    QTY_INVALID,
    COST_INVALID,
    COUNT_INVALID,
    NAME_INVALID,
    PHONE_INVALID,
    NAME_IN_USE,
    NO_CHANGE
}

sealed interface StockResult {
    data object Ok : StockResult
    data class Failed(val error: StockError) : StockResult
}

/** A product with its stock on hand. */
data class StockRow(val item: ItemEntity, val onHand: Int)

/**
 * Stock on hand = the sheet's "stock" column (opening count) + every movement stored on this phone.
 * Every change checks the MANAGE_STOCK permission here, not only in the screen.
 */
@Singleton
class StockRepository @Inject constructor(
    private val db: AppDatabase,
    private val itemDao: ItemDao,
    private val stockDao: StockDao,
    private val auth: AuthManager,
    private val audit: AuditLogger,
    settings: SettingsStore
) {
    val lowLimit: Flow<Int> = settings.lowStockLimit
    private val settingsStore = settings

    /** null = this user is not allowed to see stock. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRows(): Flow<List<StockRow>?> =
        auth.permissions.flatMapLatest { p ->
            if (Permission.MANAGE_STOCK !in p) {
                flowOf(null)
            } else {
                combine(itemDao.observeActive(), stockDao.observeSums()) { items, sums ->
                    val delta = sums.associate { it.itemId to it.delta }
                    items.filter { it.type == ItemTypes.SALE }
                        .map { StockRow(it, it.stock + (delta[it.id] ?: 0)) }
                }
            }
        }

    fun observeSuppliers(): Flow<List<SupplierEntity>> = stockDao.observeSuppliers()

    fun observeHistory(itemId: Int): Flow<List<StockMovementEntity>> = stockDao.observeHistory(itemId)

    suspend fun setLowLimit(limit: Int): StockResult {
        auth.sessionWith(Permission.MANAGE_STOCK) ?: return StockResult.Failed(StockError.NOT_ALLOWED)
        if (limit !in 0..1000) return StockResult.Failed(StockError.COUNT_INVALID)
        settingsStore.setLowStockLimit(limit)
        return StockResult.Ok
    }

    /** Goods received from a supplier: adds to the stock. */
    suspend fun addPurchase(
        itemId: Int,
        qty: Int,
        unitCostPaise: Long,
        supplierId: Long,
        note: String
    ): StockResult {
        val session = auth.sessionWith(Permission.MANAGE_STOCK) ?: return StockResult.Failed(StockError.NOT_ALLOWED)
        if (qty !in 1..MAX_QTY) return StockResult.Failed(StockError.QTY_INVALID)
        if (unitCostPaise < 0 || unitCostPaise > MAX_COST_PAISE) return StockResult.Failed(StockError.COST_INVALID)
        val item = itemDao.byId(itemId)
        if (item == null || item.type != ItemTypes.SALE) return StockResult.Failed(StockError.ITEM_NOT_FOUND)
        stockDao.insertMovement(
            StockMovementEntity(
                itemId = itemId, delta = qty, kind = StockKinds.PURCHASE, billId = 0,
                supplierId = supplierId, unitCostPaise = unitCostPaise, note = note.trim().take(60),
                userName = session.displayName, createdAt = System.currentTimeMillis()
            )
        )
        val cost = if (unitCostPaise > 0) " at " + formatRupees(unitCostPaise) else ""
        audit.log(session.displayName, "STOCK_PURCHASE", "#${item.id} ${item.name}: +$qty$cost")
        return StockResult.Ok
    }

    /** After counting the shelf: sets the stock on hand to [newCount] (stores the difference). */
    suspend fun setCount(itemId: Int, newCount: Int, note: String): StockResult {
        val session = auth.sessionWith(Permission.MANAGE_STOCK) ?: return StockResult.Failed(StockError.NOT_ALLOWED)
        if (newCount !in 0..MAX_COUNT) return StockResult.Failed(StockError.COUNT_INVALID)
        val item = itemDao.byId(itemId)
        if (item == null || item.type != ItemTypes.SALE) return StockResult.Failed(StockError.ITEM_NOT_FOUND)
        var before = 0
        val changed = db.withTransaction {
            before = item.stock + stockDao.deltaFor(itemId)
            val diff = newCount - before
            if (diff == 0) {
                false
            } else {
                stockDao.insertMovement(
                    StockMovementEntity(
                        itemId = itemId, delta = diff, kind = StockKinds.ADJUST, billId = 0,
                        supplierId = 0, unitCostPaise = 0, note = note.trim().take(60),
                        userName = session.displayName, createdAt = System.currentTimeMillis()
                    )
                )
                true
            }
        }
        if (!changed) return StockResult.Failed(StockError.NO_CHANGE)
        audit.log(session.displayName, "STOCK_COUNT", "#${item.id} ${item.name}: $before -> $newCount")
        return StockResult.Ok
    }

    suspend fun addSupplier(rawName: String, rawPhone: String): StockResult {
        val session = auth.sessionWith(Permission.MANAGE_STOCK) ?: return StockResult.Failed(StockError.NOT_ALLOWED)
        val name = rawName.trim().take(40)
        val phone = rawPhone.filter { it.isDigit() }
        if (name.isEmpty()) return StockResult.Failed(StockError.NAME_INVALID)
        if (phone.isNotEmpty() && phone.length !in 10..15) return StockResult.Failed(StockError.PHONE_INVALID)
        if (stockDao.supplierByName(name) != null) return StockResult.Failed(StockError.NAME_IN_USE)
        stockDao.insertSupplier(SupplierEntity(name = name, phone = phone))
        audit.log(session.displayName, "SUPPLIER_ADD", name)
        return StockResult.Ok
    }

    suspend fun deleteSupplier(id: Long, name: String): StockResult {
        val session = auth.sessionWith(Permission.MANAGE_STOCK) ?: return StockResult.Failed(StockError.NOT_ALLOWED)
        stockDao.deleteSupplier(id)
        audit.log(session.displayName, "SUPPLIER_DELETE", name)
        return StockResult.Ok
    }

    private companion object {
        const val MAX_QTY = 100_000
        const val MAX_COUNT = 1_000_000
        const val MAX_COST_PAISE = 100_000_000L
    }
}
