package com.computerworld.app.reports

import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Permission
import com.computerworld.app.billing.ITEM_TYPE_CUSTOM
import com.computerworld.app.billing.UserTotal
import com.computerworld.app.billing.addDays
import com.computerworld.app.billing.startOfDay
import com.computerworld.app.data.local.BillDao
import com.computerworld.app.data.local.BillEntity
import com.computerworld.app.data.local.BillLineEntity
import com.computerworld.app.data.local.BillStatus
import com.computerworld.app.data.local.ItemTypes
import com.computerworld.app.data.local.LedgerDao
import com.computerworld.app.data.local.LedgerPaymentEntity
import com.computerworld.app.data.local.PayModes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

enum class ReportPeriod { TODAY, LAST_7, THIS_MONTH, LAST_MONTH }

data class ItemTotal(val name: String, val details: String, val qty: Int, val totalPaise: Long)
data class CategoryTotal(val name: String, val totalPaise: Long)
data class DayTotal(val dayStart: Long, val count: Int, val totalPaise: Long)

data class Report(
    val allowed: Boolean = false,
    val loaded: Boolean = false,
    val period: ReportPeriod = ReportPeriod.TODAY,
    val start: Long = 0,
    /** Exclusive end of the range. */
    val end: Long = 0,
    val activeCount: Int = 0,
    val cancelledCount: Int = 0,
    val totalPaise: Long = 0,
    val discountPaise: Long = 0,
    val cashPaise: Long = 0,
    val upiPaise: Long = 0,
    val duePaise: Long = 0,
    val collectedCashPaise: Long = 0,
    val collectedUpiPaise: Long = 0,
    val servicesPaise: Long = 0,
    val productsPaise: Long = 0,
    val extraPaise: Long = 0,
    val perUser: List<UserTotal> = emptyList(),
    val topItems: List<ItemTotal> = emptyList(),
    val categories: List<CategoryTotal> = emptyList(),
    val days: List<DayTotal> = emptyList(),
    /** Only filled for users with VIEW_PROFIT. */
    val canSeeProfit: Boolean = false,
    val profitPaise: Long = 0,
    /** Sales (paise) of the lines that have a cost price: the base the profit is worked out on. */
    val profitBasePaise: Long = 0,
    val bills: List<BillEntity> = emptyList(),
    val lines: List<BillLineEntity> = emptyList()
)

fun rangeFor(period: ReportPeriod, now: Long): Pair<Long, Long> {
    val today = startOfDay(now)
    return when (period) {
        ReportPeriod.TODAY -> today to addDays(today, 1)
        ReportPeriod.LAST_7 -> addDays(today, -6) to addDays(today, 1)
        ReportPeriod.THIS_MONTH -> {
            val first = Calendar.getInstance().apply {
                timeInMillis = today
                set(Calendar.DAY_OF_MONTH, 1)
            }.timeInMillis
            val next = Calendar.getInstance().apply {
                timeInMillis = first
                add(Calendar.MONTH, 1)
            }.timeInMillis
            first to next
        }
        ReportPeriod.LAST_MONTH -> {
            val first = Calendar.getInstance().apply {
                timeInMillis = today
                set(Calendar.DAY_OF_MONTH, 1)
            }.timeInMillis
            val prev = Calendar.getInstance().apply {
                timeInMillis = first
                add(Calendar.MONTH, -1)
            }.timeInMillis
            prev to first
        }
    }
}

@Singleton
class ReportsRepository @Inject constructor(
    private val billDao: BillDao,
    private val ledgerDao: LedgerDao,
    private val auth: AuthManager
) {

    /** Live report. Without VIEW_REPORTS the result has allowed = false and no data. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(period: ReportPeriod): Flow<Report> {
        val (start, end) = rangeFor(period, System.currentTimeMillis())
        return combine(auth.session, auth.permissions) { s, p -> s to p }
            .flatMapLatest { (s, p) ->
                if (s == null || Permission.VIEW_REPORTS !in p) {
                    flowOf(Report(allowed = false, loaded = true, period = period, start = start, end = end))
                } else {
                    val profit = Permission.VIEW_PROFIT in p
                    combine(
                        billDao.observeBetween(start, end, -1L),
                        billDao.observeLinesBetween(start, end, -1L),
                        ledgerDao.observeBetween(start, end, -1L)
                    ) { bills, lines, payments ->
                        build(period, start, end, bills, lines, payments, profit)
                    }
                }
            }
    }

    private fun build(
        period: ReportPeriod,
        start: Long,
        end: Long,
        bills: List<BillEntity>,
        lines: List<BillLineEntity>,
        payments: List<LedgerPaymentEntity>,
        profit: Boolean
    ): Report {
        val active = bills.filter { it.status == BillStatus.ACTIVE }

        val perUser = active.groupBy { it.userName }
            .map { (n, list) -> UserTotal(n, list.size, list.sumOf { it.totalPaise }) }
            .sortedByDescending { it.totalPaise }

        val topItems = lines.filter { it.itemId != 0 }
            .groupBy { it.itemId }
            .map { (_, list) ->
                val first = list.first()
                ItemTotal(first.name, first.details, list.sumOf { it.qty }, list.sumOf { it.lineTotalPaise })
            }
            .sortedByDescending { it.totalPaise }
            .take(10)

        val categories = lines.groupBy { it.category }
            .map { (c, list) -> CategoryTotal(c, list.sumOf { it.lineTotalPaise }) }
            .sortedByDescending { it.totalPaise }
            .take(8)

        val days = active.groupBy { startOfDay(it.createdAt) }
            .map { (d, list) -> DayTotal(d, list.size, list.sumOf { it.totalPaise }) }
            .sortedByDescending { it.dayStart }

        val costed = lines.filter { it.costPaise > 0 }
        return Report(
            allowed = true,
            loaded = true,
            period = period,
            start = start,
            end = end,
            activeCount = active.size,
            cancelledCount = bills.size - active.size,
            totalPaise = active.sumOf { it.totalPaise },
            discountPaise = active.sumOf { it.discountPaise },
            cashPaise = active.sumOf { it.paidCashPaise },
            upiPaise = active.sumOf { it.paidUpiPaise },
            duePaise = active.sumOf { it.duePaise },
            collectedCashPaise = payments.filter { it.mode == PayModes.CASH }.sumOf { it.amountPaise },
            collectedUpiPaise = payments.filter { it.mode == PayModes.UPI }.sumOf { it.amountPaise },
            servicesPaise = lines.filter { it.itemType == ItemTypes.SERVICE }.sumOf { it.lineTotalPaise },
            productsPaise = lines.filter { it.itemType == ItemTypes.SALE }.sumOf { it.lineTotalPaise },
            extraPaise = lines.filter { it.itemType == ITEM_TYPE_CUSTOM }.sumOf { it.lineTotalPaise },
            perUser = perUser,
            topItems = topItems,
            categories = categories,
            days = days,
            canSeeProfit = profit,
            profitPaise = if (profit) costed.sumOf { it.lineTotalPaise - it.costPaise * it.qty } else 0,
            profitBasePaise = if (profit) costed.sumOf { it.lineTotalPaise } else 0,
            bills = bills,
            lines = lines
        )
    }
}
