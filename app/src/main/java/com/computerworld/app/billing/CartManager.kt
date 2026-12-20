package com.computerworld.app.billing

import com.computerworld.app.auth.AuditLogger
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Permission
import com.computerworld.app.auth.SettingsStore
import com.computerworld.app.data.local.ItemEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

const val ITEM_TYPE_CUSTOM = "custom"
/** Sanity ceiling for one unit price: Rs 1,00,000. */
const val MAX_UNIT_PAISE = 10_000_000L
const val MAX_QTY = 999

data class CartLine(
    /** Unique inside the cart (not the item id: an extra charge has item id 0). */
    val key: Long,
    /** 0 means a free-form extra charge. */
    val itemId: Int,
    val type: String,
    val category: String,
    val name: String,
    val details: String,
    val qty: Int,
    val unitPaise: Long,
    /** Price list price when the item was added. */
    val listPaise: Long,
    /** True when a Manager/Admin PIN approved this unit price. */
    val approved: Boolean
) {
    val totalPaise: Long get() = unitPaise * qty
    val isCustom: Boolean get() = itemId == 0
}

data class Cart(
    val lines: List<CartLine> = emptyList(),
    val discountPaise: Long = 0,
    val customerName: String = "",
    val customerPhone: String = ""
) {
    val subtotalPaise: Long get() = lines.sumOf { it.totalPaise }
    val totalPaise: Long get() = (subtotalPaise - discountPaise).coerceAtLeast(0)
    val itemCount: Int get() = lines.sumOf { it.qty }
    val isEmpty: Boolean get() = lines.isEmpty()
}

sealed interface AddResult {
    data object Added : AddResult
    data object NoAccess : AddResult
    data object TooMany : AddResult
}

sealed interface OverrideResult {
    data object Ok : OverrideResult
    data object NeedsApproval : OverrideResult
    data object WrongPin : OverrideResult
    data object Blocked : OverrideResult
    data object Invalid : OverrideResult
    data object NoAccess : OverrideResult
}

/**
 * The bill being prepared on this phone. Lives in memory only and is cleared on logout,
 * when another user logs in, or after the bill is saved.
 */
@Singleton
class CartManager @Inject constructor(
    private val auth: AuthManager,
    private val settings: SettingsStore,
    private val audit: AuditLogger
) {
    private val _cart = MutableStateFlow(Cart())
    val cart: StateFlow<Cart> = _cart.asStateFlow()

    private val keys = AtomicLong(1)
    private var owner: Long = -1

    init {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope.launch {
            auth.session.collect { s ->
                if (s == null || s.userId != owner) {
                    _cart.value = Cart()
                    owner = s?.userId ?: -1
                }
            }
        }
    }

    suspend fun addItem(item: ItemEntity): AddResult {
        val s = auth.sessionWith(Permission.CREATE_BILLS) ?: return AddResult.NoAccess
        if (owner != s.userId) {
            _cart.value = Cart()
            owner = s.userId
        }
        var result: AddResult = AddResult.Added
        _cart.update { c ->
            result = AddResult.Added
            val existing = c.lines.firstOrNull { it.itemId == item.id && !it.approved && it.unitPaise == item.pricePaise }
            when {
                existing != null -> {
                    if (existing.qty >= MAX_QTY) {
                        result = AddResult.TooMany
                        c
                    } else {
                        c.copy(lines = c.lines.map { if (it.key == existing.key) it.copy(qty = it.qty + 1) else it })
                    }
                }
                c.lines.size >= 60 -> {
                    result = AddResult.TooMany
                    c
                }
                else -> c.copy(
                    lines = c.lines + CartLine(
                        key = keys.getAndIncrement(),
                        itemId = item.id,
                        type = item.type,
                        category = item.category,
                        name = item.name,
                        details = item.details,
                        qty = 1,
                        unitPaise = item.pricePaise,
                        listPaise = item.pricePaise,
                        approved = false
                    )
                )
            }
        }
        return result
    }

    suspend fun addCustom(name: String, unitPaise: Long): Boolean {
        val s = auth.sessionWith(Permission.CREATE_BILLS) ?: return false
        val clean = name.trim()
        if (clean.isEmpty() || clean.length > 60) return false
        if (unitPaise <= 0 || unitPaise > MAX_UNIT_PAISE) return false
        if (owner != s.userId) {
            _cart.value = Cart()
            owner = s.userId
        }
        var added = true
        _cart.update { c ->
            if (c.lines.size >= 60) {
                added = false
                c
            } else {
                c.copy(
                    lines = c.lines + CartLine(
                        key = keys.getAndIncrement(),
                        itemId = 0,
                        type = ITEM_TYPE_CUSTOM,
                        category = "Extra",
                        name = clean,
                        details = "",
                        qty = 1,
                        unitPaise = unitPaise,
                        listPaise = unitPaise,
                        approved = false
                    )
                )
            }
        }
        return added
    }

    fun changeQty(key: Long, delta: Int) {
        _cart.update { c ->
            c.copy(lines = c.lines.map {
                if (it.key == key) it.copy(qty = (it.qty + delta).coerceIn(1, MAX_QTY)) else it
            })
        }
    }

    fun remove(key: Long) {
        _cart.update { c ->
            val lines = c.lines.filter { it.key != key }
            c.copy(lines = lines, discountPaise = if (lines.isEmpty()) 0 else c.discountPaise)
        }
    }

    fun setDiscount(paise: Long) {
        _cart.update { it.copy(discountPaise = paise.coerceAtLeast(0)) }
    }

    fun setCustomer(name: String, phone: String) {
        _cart.update { it.copy(customerName = name.take(40), customerPhone = phone.filter { c -> c.isDigit() }.take(15)) }
    }

    fun clear() {
        _cart.value = Cart()
    }

    /**
     * Changes the unit price of one line.
     * Allowed without approval when: the price list had no price, the user may edit prices,
     * the change is within the Admin-set limit, or it is an extra charge. Otherwise a Manager/Admin PIN is needed.
     */
    suspend fun overridePrice(key: Long, newPaise: Long, approverPin: String?): OverrideResult {
        val s = auth.sessionWith(Permission.CREATE_BILLS) ?: return OverrideResult.NoAccess
        val line = _cart.value.lines.firstOrNull { it.key == key } ?: return OverrideResult.Invalid
        if (newPaise < 0 || newPaise > MAX_UNIT_PAISE) return OverrideResult.Invalid
        if (line.isCustom && newPaise == 0L) return OverrideResult.Invalid

        if (line.isCustom || newPaise == line.listPaise) {
            setUnit(key, newPaise, approved = false)
            return OverrideResult.Ok
        }

        val limitPaise = settings.priceAdjustLimitRupees.first() * 100L
        val free = line.listPaise == 0L ||
            auth.hasPermission(s.role, Permission.EDIT_PRICES) ||
            abs(newPaise - line.listPaise) <= limitPaise
        if (free) {
            setUnit(key, newPaise, approved = false)
            return OverrideResult.Ok
        }

        if (approverPin == null) return OverrideResult.NeedsApproval
        return when (val r = auth.verifyApproverPin(approverPin)) {
            is AuthManager.ApprovalResult.Approved -> {
                setUnit(key, newPaise, approved = true)
                audit.log(
                    s.displayName, "PRICE_OVERRIDE_APPROVED",
                    "${line.name}: list ${line.listPaise / 100} -> ${newPaise / 100}, approved by ${r.by}"
                )
                OverrideResult.Ok
            }
            AuthManager.ApprovalResult.Wrong -> OverrideResult.WrongPin
            AuthManager.ApprovalResult.Blocked -> OverrideResult.Blocked
        }
    }

    private fun setUnit(key: Long, paise: Long, approved: Boolean) {
        _cart.update { c ->
            c.copy(lines = c.lines.map {
                if (it.key == key) it.copy(unitPaise = paise, approved = approved) else it
            })
        }
    }
}
