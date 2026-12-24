package com.computerworld.app.billing

import androidx.room.withTransaction
import com.computerworld.app.auth.AuditLogger
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Permission
import com.computerworld.app.auth.SettingsStore
import com.computerworld.app.data.local.AppDatabase
import com.computerworld.app.data.local.BillCounterEntity
import com.computerworld.app.data.local.BillDao
import com.computerworld.app.data.local.BillEntity
import com.computerworld.app.data.local.BillLineEntity
import com.computerworld.app.data.local.BillStatus
import com.computerworld.app.data.local.CustomerDao
import com.computerworld.app.data.local.LedgerDao
import com.computerworld.app.data.local.LedgerPaymentEntity
import com.computerworld.app.data.local.PayModes
import com.computerworld.app.customers.resolveCustomerId
import com.computerworld.app.data.local.ItemDao
import com.computerworld.app.data.local.ItemTypes
import com.computerworld.app.data.local.StockDao
import com.computerworld.app.data.local.StockKinds
import com.computerworld.app.data.local.StockMovementEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

enum class BillError {
    NOT_ALLOWED,
    EMPTY_CART,
    DISCOUNT_NOT_ALLOWED,
    DISCOUNT_TOO_HIGH,
    PRICE_NOT_APPROVED,
    ITEM_UNAVAILABLE,
    INVALID_LINE,
    INVALID_PAYMENT,
    CUSTOMER_REQUIRED,
    PHONE_INVALID,
    SAVE_FAILED
}

sealed interface BillResult {
    data class Created(val billId: Long, val billNumber: String) : BillResult
    data class Failed(val error: BillError, val detail: String = "") : BillResult
}

sealed interface CancelResult {
    data object Ok : CancelResult
    data object NotAllowed : CancelResult
    data object ReasonNeeded : CancelResult
    data object AlreadyCancelled : CancelResult
}

data class BillWithLines(val bill: BillEntity, val lines: List<BillLineEntity>)

data class UserTotal(val name: String, val count: Int, val totalPaise: Long)

data class DaySummary(
    val bills: List<BillEntity> = emptyList(),
    val activeCount: Int = 0,
    val cancelledCount: Int = 0,
    val totalPaise: Long = 0,
    val cashPaise: Long = 0,
    val upiPaise: Long = 0,
    val duePaise: Long = 0,
    val collectedCashPaise: Long = 0,
    val collectedUpiPaise: Long = 0,
    val discountPaise: Long = 0,
    val servicesPaise: Long = 0,
    val productsPaise: Long = 0,
    val extraPaise: Long = 0,
    val perUser: List<UserTotal> = emptyList(),
    /** True when this user sees every user's bills (VIEW_REPORTS), false for "own bills only". */
    val allUsers: Boolean = false,
    val loggedIn: Boolean = false
)

@Singleton
class BillRepository @Inject constructor(
    private val db: AppDatabase,
    private val billDao: BillDao,
    private val itemDao: ItemDao,
    private val customerDao: CustomerDao,
    private val ledgerDao: LedgerDao,
    private val stockDao: StockDao,
    private val auth: AuthManager,
    private val audit: AuditLogger,
    private val settings: SettingsStore
) {

    /**
     * Saves the bill. Every rule is checked again here (not only in the screen):
     * permission, price overrides, discount, payment and the customer for credit.
     */
    suspend fun createBill(cart: Cart, cashPaise: Long, upiPaise: Long): BillResult {
        val session = auth.sessionWith(Permission.CREATE_BILLS)
            ?: return BillResult.Failed(BillError.NOT_ALLOWED)
        if (cart.lines.isEmpty()) return BillResult.Failed(BillError.EMPTY_CART)

        val canEditPrices = auth.hasPermission(session.role, Permission.EDIT_PRICES)
        val limitPaise = settings.priceAdjustLimitRupees.first() * 100L

        val lines = ArrayList<BillLineEntity>()
        for (l in cart.lines) {
            if (l.qty !in 1..MAX_QTY || l.unitPaise < 0 || l.unitPaise > MAX_UNIT_PAISE) {
                return BillResult.Failed(BillError.INVALID_LINE, l.name)
            }
            if (l.itemId == 0) {
                val name = l.name.trim()
                if (name.isEmpty() || name.length > 60 || l.unitPaise <= 0) {
                    return BillResult.Failed(BillError.INVALID_LINE, l.name)
                }
                lines.add(
                    BillLineEntity(
                        billId = 0, itemId = 0, itemType = ITEM_TYPE_CUSTOM, category = "Extra",
                        name = name, details = "", qty = l.qty, unitPaise = l.unitPaise,
                        listPaise = l.unitPaise, lineTotalPaise = l.unitPaise * l.qty, costPaise = 0
                    )
                )
            } else {
                val item = itemDao.byId(l.itemId)
                if (item == null || !item.active) {
                    return BillResult.Failed(BillError.ITEM_UNAVAILABLE, l.name)
                }
                val list = item.pricePaise
                val free = l.unitPaise == list || list == 0L || canEditPrices ||
                    abs(l.unitPaise - list) <= limitPaise
                if (!free && !l.approved) {
                    return BillResult.Failed(BillError.PRICE_NOT_APPROVED, l.name)
                }
                lines.add(
                    BillLineEntity(
                        billId = 0, itemId = item.id, itemType = item.type, category = item.category,
                        name = item.name, details = item.details, qty = l.qty, unitPaise = l.unitPaise,
                        listPaise = list, lineTotalPaise = l.unitPaise * l.qty, costPaise = item.costPaise
                    )
                )
            }
        }

        val subtotal = lines.sumOf { it.lineTotalPaise }
        val discount = cart.discountPaise
        if (discount < 0) return BillResult.Failed(BillError.INVALID_PAYMENT)
        if (discount > 0) {
            if (auth.sessionWith(Permission.APPLY_DISCOUNT) == null) {
                return BillResult.Failed(BillError.DISCOUNT_NOT_ALLOWED)
            }
            if (discount > subtotal) return BillResult.Failed(BillError.DISCOUNT_TOO_HIGH)
        }
        val total = subtotal - discount

        if (cashPaise < 0 || upiPaise < 0 || cashPaise + upiPaise > total) {
            return BillResult.Failed(BillError.INVALID_PAYMENT)
        }
        val due = total - cashPaise - upiPaise

        val name = cart.customerName.trim().take(40)
        val phone = cart.customerPhone.filter { it.isDigit() }
        if (phone.isNotEmpty() && phone.length !in 10..15) {
            return BillResult.Failed(BillError.PHONE_INVALID)
        }
        if (due > 0 && name.isEmpty()) return BillResult.Failed(BillError.CUSTOMER_REQUIRED)

        val series = settings.billSeries.first()
        val now = System.currentTimeMillis()
        val dayKey = SimpleDateFormat("yyMMdd", Locale.US).format(Date(now))
        val counterKey = series + dayKey

        return try {
            var number = ""
            val billId = db.withTransaction {
                val next = (billDao.lastNumber(counterKey) ?: 0) + 1
                billDao.upsertCounter(BillCounterEntity(counterKey, next))
                number = series + dayKey + "-" + next.toString().padStart(3, '0')
                val customerId = resolveCustomerId(customerDao, name, phone, now)
                val id = billDao.insertBill(
                    BillEntity(
                        billNumber = number,
                        createdAt = now,
                        userId = session.userId,
                        userName = session.displayName,
                        customerName = name,
                        customerPhone = phone,
                        subtotalPaise = subtotal,
                        discountPaise = discount,
                        totalPaise = total,
                        paidCashPaise = cashPaise,
                        paidUpiPaise = upiPaise,
                        duePaise = due,
                        status = BillStatus.ACTIVE,
                        cancelReason = "",
                        cancelledAt = 0,
                        cancelledBy = "",
                        customerId = customerId
                    )
                )
                billDao.insertLines(lines.map { it.copy(billId = id) })
                // Products leave the stock (can go below zero: selling is never blocked).
                val movements = lines
                    .filter { it.itemType == ItemTypes.SALE && it.itemId != 0 }
                    .map {
                        StockMovementEntity(
                            itemId = it.itemId, delta = -it.qty, kind = StockKinds.SALE, billId = id,
                            supplierId = 0, unitCostPaise = 0, note = number,
                            userName = session.displayName, createdAt = now
                        )
                    }
                if (movements.isNotEmpty()) stockDao.insertMovements(movements)
                id
            }
            val overrides = lines.count { it.unitPaise != it.listPaise && it.itemId != 0 }
            audit.log(
                session.displayName, "BILL_CREATED",
                "$number total ${total / 100}" + if (overrides > 0) ", $overrides price change(s)" else ""
            )
            BillResult.Created(billId, number)
        } catch (e: Exception) {
            BillResult.Failed(BillError.SAVE_FAILED, e.message ?: "")
        }
    }

    suspend fun cancelBill(billId: Long, reason: String): CancelResult {
        val session = auth.sessionWith(Permission.CANCEL_BILLS) ?: return CancelResult.NotAllowed
        val clean = reason.trim()
        if (clean.length < 3) return CancelResult.ReasonNeeded
        val bill = billDao.billById(billId) ?: return CancelResult.NotAllowed
        val now = System.currentTimeMillis()
        val rows = db.withTransaction {
            val changed = billDao.cancel(billId, clean.take(120), now, session.displayName)
            if (changed > 0) {
                // The goods come back into stock.
                val back = stockDao.salesForBill(billId).map {
                    StockMovementEntity(
                        itemId = it.itemId, delta = -it.delta, kind = StockKinds.SALE_CANCEL, billId = billId,
                        supplierId = 0, unitCostPaise = 0, note = bill.billNumber,
                        userName = session.displayName, createdAt = now
                    )
                }
                if (back.isNotEmpty()) stockDao.insertMovements(back)
            }
            changed
        }
        if (rows == 0) return CancelResult.AlreadyCancelled
        audit.log(session.displayName, "BILL_CANCELLED", "${bill.billNumber}: ${clean.take(120)}")
        return CancelResult.Ok
    }

    /** Loads one bill. Users without VIEW_REPORTS can only open their own bills. */
    suspend fun loadBill(billId: Long): BillWithLines? {
        val session = auth.session.value ?: return null
        val bill = billDao.billById(billId) ?: return null
        if (bill.userId != session.userId && auth.sessionWith(Permission.VIEW_REPORTS) == null) return null
        return BillWithLines(bill, billDao.linesFor(billId))
    }

    suspend fun canCancel(): Boolean = auth.sessionWith(Permission.CANCEL_BILLS) != null

    /** Live summary of one day (dayStart = local midnight in millis). */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDay(dayStart: Long): Flow<DaySummary> {
        val end = Calendar.getInstance().apply {
            timeInMillis = dayStart
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
        return combine(auth.session, auth.permissions) { s, p -> s to p }
            .flatMapLatest { (s, p) ->
                if (s == null) {
                    flowOf(DaySummary(loggedIn = false))
                } else {
                    val all = Permission.VIEW_REPORTS in p
                    val userId = if (all) -1L else s.userId
                    combine(
                        billDao.observeBetween(dayStart, end, userId),
                        billDao.observeLinesBetween(dayStart, end, userId),
                        ledgerDao.observeBetween(dayStart, end, userId)
                    ) { bills, lines, payments -> summarize(bills, lines, payments, all) }
                }
            }
    }

    private fun summarize(
        bills: List<BillEntity>,
        lines: List<BillLineEntity>,
        payments: List<LedgerPaymentEntity>,
        allUsers: Boolean
    ): DaySummary {
        val active = bills.filter { it.status == BillStatus.ACTIVE }
        val perUser = active.groupBy { it.userName }
            .map { (n, list) -> UserTotal(n, list.size, list.sumOf { it.totalPaise }) }
            .sortedByDescending { it.totalPaise }
        return DaySummary(
            bills = bills,
            activeCount = active.size,
            cancelledCount = bills.size - active.size,
            totalPaise = active.sumOf { it.totalPaise },
            cashPaise = active.sumOf { it.paidCashPaise },
            upiPaise = active.sumOf { it.paidUpiPaise },
            duePaise = active.sumOf { it.duePaise },
            collectedCashPaise = payments.filter { it.mode == PayModes.CASH }.sumOf { it.amountPaise },
            collectedUpiPaise = payments.filter { it.mode == PayModes.UPI }.sumOf { it.amountPaise },
            discountPaise = active.sumOf { it.discountPaise },
            servicesPaise = lines.filter { it.itemType == ItemTypes.SERVICE }.sumOf { it.lineTotalPaise },
            productsPaise = lines.filter { it.itemType == ItemTypes.SALE }.sumOf { it.lineTotalPaise },
            extraPaise = lines.filter { it.itemType == ITEM_TYPE_CUSTOM }.sumOf { it.lineTotalPaise },
            perUser = perUser,
            allUsers = allUsers,
            loggedIn = true
        )
    }
}

/** Local midnight of the day containing [millis]. */
fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

fun addDays(dayStart: Long, days: Int): Long = Calendar.getInstance().apply {
    timeInMillis = dayStart
    add(Calendar.DAY_OF_YEAR, days)
}.timeInMillis
