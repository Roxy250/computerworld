package com.computerworld.app.tracker

import com.computerworld.app.auth.AuditLogger
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Permission
import com.computerworld.app.customers.resolveCustomerId
import com.computerworld.app.data.local.AppStatuses
import com.computerworld.app.data.local.ApplicationDao
import com.computerworld.app.data.local.ApplicationEntity
import com.computerworld.app.data.local.CustomerDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

enum class AppError {
    NOT_ALLOWED,
    NOT_FOUND,
    SERVICE_EMPTY,
    NAME_EMPTY,
    PHONE_INVALID,
    REF_INVALID,
    REF_LOOKS_LIKE_AADHAAR,
    BAD_STATUS
}

sealed interface AppResult {
    data class Ok(val id: Long = 0) : AppResult
    data class Failed(val error: AppError) : AppResult
}

@Singleton
class ApplicationRepository @Inject constructor(
    private val dao: ApplicationDao,
    private val customerDao: CustomerDao,
    private val auth: AuthManager,
    private val audit: AuditLogger
) {

    /** Null means the user may not see applications. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAll(): Flow<List<ApplicationEntity>?> =
        combine(auth.session, auth.permissions) { s, p -> s != null && Permission.MANAGE_APPLICATIONS in p }
            .flatMapLatest { ok -> if (ok) dao.observeAll() else flowOf(null) }

    suspend fun canCreate(): Boolean = auth.sessionWith(Permission.MANAGE_APPLICATIONS) != null

    /**
     * The reference must be the acknowledgment / ARN / request number, never an Aadhaar number:
     * a plain 12-digit number is refused so Aadhaar numbers are not stored by mistake.
     */
    private fun checkRef(raw: String): AppError? {
        val ref = raw.trim()
        if (ref.length > 30) return AppError.REF_INVALID
        if (!ref.all { it.isLetterOrDigit() || it == '-' || it == '/' || it == ' ' || it == '.' }) {
            return AppError.REF_INVALID
        }
        val digits = ref.filter { it.isDigit() }
        val onlyDigitsAndSeparators = ref.all { it.isDigit() || it == ' ' || it == '-' }
        if (onlyDigitsAndSeparators && digits.length == 12) return AppError.REF_LOOKS_LIKE_AADHAAR
        return null
    }

    suspend fun create(
        service: String,
        refNo: String,
        expectedAt: Long,
        customerName: String,
        customerPhone: String,
        billId: Long
    ): AppResult {
        val s = auth.sessionWith(Permission.MANAGE_APPLICATIONS) ?: return AppResult.Failed(AppError.NOT_ALLOWED)
        val svc = service.trim()
        val name = customerName.trim()
        val phone = customerPhone.filter { it.isDigit() }
        if (svc.isEmpty() || svc.length > 60) return AppResult.Failed(AppError.SERVICE_EMPTY)
        if (name.isEmpty()) return AppResult.Failed(AppError.NAME_EMPTY)
        if (phone.isNotEmpty() && phone.length !in 10..15) return AppResult.Failed(AppError.PHONE_INVALID)
        checkRef(refNo)?.let { return AppResult.Failed(it) }

        val now = System.currentTimeMillis()
        val customerId = resolveCustomerId(customerDao, name, phone, now)
        val id = dao.insert(
            ApplicationEntity(
                serviceName = svc,
                refNo = refNo.trim(),
                status = AppStatuses.APPLIED,
                expectedAt = if (expectedAt > 0) expectedAt else 0,
                customerId = customerId,
                customerName = name.take(40),
                customerPhone = phone,
                billId = billId,
                createdAt = now,
                updatedAt = now,
                createdBy = s.displayName
            )
        )
        audit.log(s.displayName, "APPLICATION_ADDED", "$svc for $name")
        return AppResult.Ok(id)
    }

    suspend fun updateDetails(id: Long, refNo: String, expectedAt: Long): AppResult {
        val s = auth.sessionWith(Permission.MANAGE_APPLICATIONS) ?: return AppResult.Failed(AppError.NOT_ALLOWED)
        checkRef(refNo)?.let { return AppResult.Failed(it) }
        val app = dao.byId(id) ?: return AppResult.Failed(AppError.NOT_FOUND)
        dao.update(app.copy(refNo = refNo.trim(), expectedAt = if (expectedAt > 0) expectedAt else 0, updatedAt = System.currentTimeMillis()))
        audit.log(s.displayName, "APPLICATION_EDITED", "${app.serviceName} for ${app.customerName}")
        return AppResult.Ok(id)
    }

    suspend fun setStatus(id: Long, status: String): AppResult {
        val s = auth.sessionWith(Permission.MANAGE_APPLICATIONS) ?: return AppResult.Failed(AppError.NOT_ALLOWED)
        if (status !in AppStatuses.ALL) return AppResult.Failed(AppError.BAD_STATUS)
        val app = dao.byId(id) ?: return AppResult.Failed(AppError.NOT_FOUND)
        if (app.status == status) return AppResult.Ok(id)
        dao.update(app.copy(status = status, updatedAt = System.currentTimeMillis()))
        audit.log(s.displayName, "APPLICATION_STATUS", "${app.serviceName} for ${app.customerName}: ${app.status} -> $status")
        return AppResult.Ok(id)
    }
}
