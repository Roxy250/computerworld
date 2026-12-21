package com.computerworld.app.customers

import androidx.room.withTransaction
import com.computerworld.app.auth.AuditLogger
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Permission
import com.computerworld.app.core.formatRupees
import com.computerworld.app.data.local.AppDatabase
import com.computerworld.app.data.local.BillDao
import com.computerworld.app.data.local.BillEntity
import com.computerworld.app.data.local.CustomerDao
import com.computerworld.app.data.local.CustomerEntity
import com.computerworld.app.data.local.CustomerRow
import com.computerworld.app.data.local.LedgerDao
import com.computerworld.app.data.local.LedgerPaymentEntity
import com.computerworld.app.data.local.PayModes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

enum class CustomerError {
    NOT_ALLOWED,
    NOT_FOUND,
    NAME_EMPTY,
    PHONE_INVALID,
    PHONE_IN_USE,
    AMOUNT_INVALID,
    TOO_MUCH,
    REASON_NEEDED,
    ALREADY_VOIDED
}

sealed interface CustomerResult {
    data class Ok(val id: Long = 0) : CustomerResult
    data class Failed(val error: CustomerError) : CustomerResult
}

/**
 * Finds the customer for a bill or application, or creates one.
 * Same phone = same customer. Without a phone, the same name (ignoring case) is reused.
 * Returns 0 when neither a name nor a phone is given (walk-in).
 */
suspend fun resolveCustomerId(dao: CustomerDao, rawName: String, rawPhone: String, now: Long): Long {
    val name = rawName.trim().take(40)
    val phone = rawPhone.filter { it.isDigit() }
    if (name.isEmpty() && phone.isEmpty()) return 0
    if (phone.isNotEmpty()) {
        val existing = dao.byPhone(phone)
        if (existing != null) {
            if (existing.name.isBlank() && name.isNotEmpty()) dao.update(existing.copy(name = name))
            return existing.id
        }
        return dao.insert(CustomerEntity(name = name, phone = phone, createdAt = now))
    }
    val existing = dao.byNameNoPhone(name)
    if (existing != null) return existing.id
    return dao.insert(CustomerEntity(name = name, phone = "", createdAt = now))
}

@Singleton
class CustomerRepository @Inject constructor(
    private val db: AppDatabase,
    private val customerDao: CustomerDao,
    private val ledgerDao: LedgerDao,
    private val billDao: BillDao,
    private val auth: AuthManager,
    private val audit: AuditLogger
) {

    /** Null means the user may not see customers. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAll(): Flow<List<CustomerRow>?> =
        combine(auth.session, auth.permissions) { s, p -> s != null && Permission.VIEW_CUSTOMERS in p }
            .flatMapLatest { ok -> if (ok) customerDao.observeRows() else flowOf(null) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRow(id: Long): Flow<CustomerRow?> =
        combine(auth.session, auth.permissions) { s, p -> s != null && Permission.VIEW_CUSTOMERS in p }
            .flatMapLatest { ok -> if (ok) customerDao.observeRow(id) else flowOf(null) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeBills(id: Long): Flow<List<BillEntity>> =
        combine(auth.session, auth.permissions) { s, p -> s != null && Permission.VIEW_CUSTOMERS in p }
            .flatMapLatest { ok -> if (ok) billDao.observeForCustomer(id) else flowOf(emptyList()) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePayments(id: Long): Flow<List<LedgerPaymentEntity>> =
        combine(auth.session, auth.permissions) { s, p -> s != null && Permission.VIEW_CUSTOMERS in p }
            .flatMapLatest { ok -> if (ok) ledgerDao.observeFor(id) else flowOf(emptyList()) }

    /** Adds (id = 0) or edits a customer's name and phone. */
    suspend fun save(id: Long, rawName: String, rawPhone: String): CustomerResult {
        val s = auth.sessionWith(Permission.VIEW_CUSTOMERS) ?: return CustomerResult.Failed(CustomerError.NOT_ALLOWED)
        val name = rawName.trim().take(40)
        val phone = rawPhone.filter { it.isDigit() }
        if (name.isEmpty()) return CustomerResult.Failed(CustomerError.NAME_EMPTY)
        if (phone.isNotEmpty() && phone.length !in 10..15) return CustomerResult.Failed(CustomerError.PHONE_INVALID)
        if (phone.isNotEmpty()) {
            val other = customerDao.byPhone(phone)
            if (other != null && other.id != id) return CustomerResult.Failed(CustomerError.PHONE_IN_USE)
        }
        return if (id == 0L) {
            val newId = customerDao.insert(CustomerEntity(name = name, phone = phone, createdAt = System.currentTimeMillis()))
            audit.log(s.displayName, "CUSTOMER_ADDED", name)
            CustomerResult.Ok(newId)
        } else {
            val existing = customerDao.byId(id) ?: return CustomerResult.Failed(CustomerError.NOT_FOUND)
            customerDao.update(existing.copy(name = name, phone = phone))
            audit.log(s.displayName, "CUSTOMER_EDITED", "${existing.name} -> $name")
            CustomerResult.Ok(id)
        }
    }

    /** Records money received against what the customer owes. It cannot be more than the balance. */
    suspend fun receivePayment(customerId: Long, amountPaise: Long, mode: String): CustomerResult {
        val s = auth.sessionWith(Permission.COLLECT_PAYMENTS) ?: return CustomerResult.Failed(CustomerError.NOT_ALLOWED)
        if (mode != PayModes.CASH && mode != PayModes.UPI) return CustomerResult.Failed(CustomerError.AMOUNT_INVALID)
        if (amountPaise <= 0) return CustomerResult.Failed(CustomerError.AMOUNT_INVALID)
        return try {
            var result: CustomerResult = CustomerResult.Ok()
            db.withTransaction {
                val customer = customerDao.byId(customerId)
                if (customer == null) {
                    result = CustomerResult.Failed(CustomerError.NOT_FOUND)
                } else {
                    val balance = ledgerDao.billedDue(customerId) - ledgerDao.paidTotal(customerId)
                    if (amountPaise > balance) {
                        result = CustomerResult.Failed(CustomerError.TOO_MUCH)
                    } else {
                        val id = ledgerDao.insert(
                            LedgerPaymentEntity(
                                customerId = customerId,
                                amountPaise = amountPaise,
                                mode = mode,
                                createdAt = System.currentTimeMillis(),
                                userId = s.userId,
                                userName = s.displayName,
                                voided = false,
                                voidReason = "",
                                voidedBy = ""
                            )
                        )
                        result = CustomerResult.Ok(id)
                    }
                }
            }
            if (result is CustomerResult.Ok) {
                audit.log(s.displayName, "PAYMENT_RECEIVED", "${formatRupees(amountPaise)} $mode, customer #$customerId")
            }
            result
        } catch (e: Exception) {
            CustomerResult.Failed(CustomerError.NOT_FOUND)
        }
    }

    /** Cancels a wrongly entered receipt (needs the "Cancel bills" permission and a reason). */
    suspend fun voidPayment(paymentId: Long, reason: String): CustomerResult {
        val s = auth.sessionWith(Permission.CANCEL_BILLS) ?: return CustomerResult.Failed(CustomerError.NOT_ALLOWED)
        val clean = reason.trim()
        if (clean.length < 3) return CustomerResult.Failed(CustomerError.REASON_NEEDED)
        val payment = ledgerDao.byId(paymentId) ?: return CustomerResult.Failed(CustomerError.NOT_FOUND)
        if (ledgerDao.markVoided(paymentId, clean.take(120), s.displayName) == 0) {
            return CustomerResult.Failed(CustomerError.ALREADY_VOIDED)
        }
        audit.log(s.displayName, "PAYMENT_VOIDED", "${formatRupees(payment.amountPaise)}, customer #${payment.customerId}: ${clean.take(120)}")
        return CustomerResult.Ok(paymentId)
    }
}
